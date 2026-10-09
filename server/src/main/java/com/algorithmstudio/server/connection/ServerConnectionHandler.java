package com.algorithmstudio.server.connection;

import com.algorithmstudio.protocol.codec.ProtocolJsonCodec;
import com.algorithmstudio.protocol.codec.StrictElement;
import com.algorithmstudio.protocol.codec.StrictJsonParser;
import com.algorithmstudio.protocol.codec.StrictObject;
import com.algorithmstudio.protocol.codec.StrictPrimitive;
import com.algorithmstudio.protocol.crypto.CryptoException;
import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.protocol.envelope.ErrorPayload;
import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.FramingException;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.server.compute.ServerBusyException;
import com.algorithmstudio.server.compute.ServerComputePool;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;

import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Handles communication, request decoding, cancellation coordination,
 * and guarded response delivery for a single client connection (PROTOCOL_V1 §1, §4.3, §5.2, §6.1).
 *
 * Invariants:
 * 1. Bounded reader loop: detects EOF/disconnect immediately and cancels active compute.
 * 2. Exactly one in-flight RPC per channel; pipelining attempts fail closed immediately without fabricating UUID.
 * 3. Total monotonic compute deadline (default 10s) including work queue wait time.
 * 4. Deadline watchdog never performs blocking writes on scheduler thread; offloads to dedicated responseExecutor.
 * 5. Reply delivery owner exclusively clears state; cancelled/late workers cannot clear state or timers.
 * 6. All socket writes (normal and error) are bounded with atomic disarm/expiry.
 * 7. Saturated compute queue returns ErrorCode.SERVER_BUSY.
 * 8. Bounded output serialization (body overhead 45 + payload <= 16 MiB) returns RESOURCE_LIMIT.
 * 9. Safe error mapping: stack traces, passwords, and cryptographic keys are strictly excluded.
 */
public final class ServerConnectionHandler implements Runnable {

    private final ConnectionContext context;
    private final ServerConfig config;
    private final OperationDispatcher dispatcher;
    private final ServerComputePool computePool;
    private final ScheduledExecutorService scheduler;
    private final ConnectionRegistry registry;
    private final Executor responseExecutor;
    private final AtomicBoolean running = new AtomicBoolean(true);

    public ServerConnectionHandler(ConnectionContext context,
                                   ServerConfig config,
                                   OperationDispatcher dispatcher,
                                   ServerComputePool computePool,
                                   ScheduledExecutorService scheduler,
                                   ConnectionRegistry registry) {
        this(context, config, dispatcher, computePool, scheduler, registry,
                Executors.newFixedThreadPool(2, r -> {
                    Thread t = new Thread(r, "algovisual-default-response-writer");
                    t.setDaemon(true);
                    return t;
                }));
    }

    public ServerConnectionHandler(ConnectionContext context,
                                   ServerConfig config,
                                   OperationDispatcher dispatcher,
                                   ServerComputePool computePool,
                                   ScheduledExecutorService scheduler,
                                   ConnectionRegistry registry,
                                   Executor responseExecutor) {
        this.context = Objects.requireNonNull(context, "context cannot be null");
        this.config = Objects.requireNonNull(config, "config cannot be null");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher cannot be null");
        this.computePool = Objects.requireNonNull(computePool, "computePool cannot be null");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler cannot be null");
        this.registry = Objects.requireNonNull(registry, "registry cannot be null");
        this.responseExecutor = Objects.requireNonNull(responseExecutor, "responseExecutor cannot be null");
    }

    @Override
    public void run() {
        EncryptedChannel channel = context.getChannel();
        try {
            // Set socket idle timeout (default 10 minutes)
            try {
                context.getSocket().setSoTimeout(config.getSessionIdleTimeoutMs());
            } catch (SocketException e) {
                return;
            }

            while (running.get() && channel.isOpen() && !context.isCloseAfterResponse()) {
                byte[] frameBytes;
                try {
                    frameBytes = channel.read();
                } catch (FramingException | CryptoException | SocketTimeoutException | SocketException e) {
                    // Framing/crypto tamper, idle timeout, or connection dropped: close channel
                    break;
                } catch (IOException e) {
                    break;
                }

                if (frameBytes == null) {
                    // Clean client EOF: break reader loop
                    break;
                }

                // Check for pipelining violation (exactly 1 in-flight RPC allowed per channel)
                boolean admissionReady;
                try {
                    admissionReady = context.awaitDeliveryHandoff(config.getRequestTimeoutMs());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
                if (!admissionReady || context.isCloseAfterResponse()) {
                    // Protocol v1 does not support pipelining: fail closed immediately without fabricating UUID
                    break;
                }

                // Decode request envelope
                RequestEnvelope<?> request;
                try {
                    request = ProtocolJsonCodec.decodeRequest(frameBytes);
                } catch (ProtocolSyntaxException pse) {
                    String trustedRequestId = tryExtractTrustworthyRequestId(frameBytes);
                    if (trustedRequestId != null) {
                        // Trustworthy UUID: return correlated syntax error with bounded write
                        RequestLifecycle syntaxLifecycle = context.tryBeginRpc(trustedRequestId,
                                System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(config.getRequestTimeoutMs()));
                        if (syntaxLifecycle != null) {
                            if (syntaxLifecycle.tryBeginTerminalResponse()) {
                                try {
                                    sendErrorResponseDirect(channel, trustedRequestId, pse.getErrorCode(),
                                            pse.getMessage(), pse.getDetails(), pse.getErrorCode().isDefaultRetryable());
                                } finally {
                                    syntaxLifecycle.markCompleted();
                                    syntaxLifecycle.cleanup();
                                    context.endRpc(syntaxLifecycle);
                                }
                            }
                            continue;
                        } else {
                            break;
                        }
                    } else {
                        // Malformed structure or untrustworthy requestId: fail closed
                        break;
                    }
                }

                // Install request lifecycle before queuing in compute pool
                long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(config.getComputeDeadlineMs());
                RequestLifecycle lifecycle = context.tryBeginRpc(request.getRequestId(), deadlineNanos);
                if (lifecycle == null) {
                    // Connection closed or unexpected conflict: break
                    break;
                }

                // Offload compute to bounded compute pool
                submitComputeTask(request, lifecycle);
            }

        } finally {
            // Clean up: cancel in-flight compute promptly on disconnect or loop termination
            running.set(false);
            context.cancelActiveCompute();
            context.closeQuietly();
            registry.release(context.getSessionId());
        }
    }

    private void submitComputeTask(RequestEnvelope<?> request, RequestLifecycle lifecycle) {
        final EncryptedChannel channel = context.getChannel();

        // Watchdog to enforce 10s monotonic compute deadline including queue wait time.
        // Invariant: deadline callback NEVER performs blocking writes on scheduler thread.
        final ScheduledFuture<?> deadlineWatchdog = scheduler.schedule(() -> {
            if (lifecycle.tryBeginTerminalResponse()) {
                long claimTimeNanos = System.nanoTime();
                long deliveryDeadlineNanos = claimTimeNanos + TimeUnit.MILLISECONDS.toNanos(config.getRequestTimeoutMs());
                lifecycle.cancel(); // Promptly cancels compute task and interrupts worker
                try {
                    responseExecutor.execute(() -> {
                        try {
                            if (System.nanoTime() > deliveryDeadlineNanos || !channel.isOpen()) {
                                context.closeQuietly();
                                return;
                            }
                            long remainingMs = TimeUnit.NANOSECONDS.toMillis(deliveryDeadlineNanos - System.nanoTime());
                            long writeTimeoutMs = Math.max(100, Math.min(config.getRequestTimeoutMs(), remainingMs));
                            sendErrorResponseDirect(channel, lifecycle.getRequestId(), ErrorCode.TIMEOUT,
                                    "Thời gian xử lý tính toán đã quá thời hạn (10s bao gồm thời gian chờ hàng đợi).",
                                    Collections.emptyList(), true, writeTimeoutMs);
                        } finally {
                            lifecycle.markCompleted();
                            lifecycle.cleanup();
                            context.endRpc(lifecycle);
                        }
                    });
                } catch (RejectedExecutionException ree) {
                    context.closeQuietly();
                    lifecycle.markCompleted();
                    lifecycle.cleanup();
                    context.endRpc(lifecycle);
                }
            }
        }, config.getComputeDeadlineMs(), TimeUnit.MILLISECONDS);

        lifecycle.setWatchdogFuture(deadlineWatchdog);

        try {
            Future<?> future = computePool.submit(() -> {
                boolean isDeliveryOwner = false;
                try {
                    // Monotonic deadline and interrupt check before execution
                    if (System.nanoTime() > lifecycle.getDeadlineNanos() || Thread.currentThread().isInterrupted() || lifecycle.isCancelled()) {
                        if (lifecycle.tryBeginTerminalResponse()) {
                            isDeliveryOwner = true;
                            sendErrorResponseDirect(channel, lifecycle.getRequestId(), ErrorCode.TIMEOUT,
                                    "Thời gian xử lý tính toán đã quá thời hạn (10s bao gồm thời gian chờ hàng đợi).",
                                    Collections.emptyList(), true);
                        }
                        return;
                    }

                    // Dispatch to operation handler
                    ResponseEnvelope<?> response = dispatcher.dispatch(request, context);

                    // Check deadline/interrupt after handler execution
                    if (Thread.currentThread().isInterrupted() || System.nanoTime() > lifecycle.getDeadlineNanos() || lifecycle.isCancelled()) {
                        if (System.nanoTime() > lifecycle.getDeadlineNanos()) {
                            if (lifecycle.tryBeginTerminalResponse()) {
                                isDeliveryOwner = true;
                                sendErrorResponseDirect(channel, lifecycle.getRequestId(), ErrorCode.TIMEOUT,
                                        "Thời gian xử lý tính toán đã quá thời hạn (10s bao gồm thời gian chờ hàng đợi).",
                                        Collections.emptyList(), true);
                            }
                        }
                        return;
                    }

                    // Bounded streaming serialization enforcing 16 MiB limit with 45-byte crypto overhead
                    byte[] responseBytes;
                    try {
                        responseBytes = BoundedResponseSerializer.serializeResponse(response);
                    } catch (ResponseTooLargeException e) {
                        if (lifecycle.tryBeginTerminalResponse()) {
                            isDeliveryOwner = true;
                            sendErrorResponseDirect(channel, lifecycle.getRequestId(), ErrorCode.RESOURCE_LIMIT,
                                    "Kích thước dữ liệu phản hồi vượt quá giới hạn tối đa cho phép (16 MiB).",
                                    Collections.emptyList(), false);
                        }
                        return;
                    }

                    // Monotonic deadline check after serialization before committing write
                    if (System.nanoTime() > lifecycle.getDeadlineNanos()) {
                        if (lifecycle.tryBeginTerminalResponse()) {
                            isDeliveryOwner = true;
                            sendErrorResponseDirect(channel, lifecycle.getRequestId(), ErrorCode.TIMEOUT,
                                    "Thời gian xử lý tính toán đã quá thời hạn (10s bao gồm thời gian chờ hàng đợi).",
                                    Collections.emptyList(), true);
                        }
                        return;
                    }

                    // Single terminal response write with bounded deadline guard
                    if (lifecycle.tryBeginTerminalResponse()) {
                        isDeliveryOwner = true;
                        WriteDeadlineGuard.writeGuarded(channel, responseBytes, scheduler, config.getRequestTimeoutMs());
                    }

                } catch (InterruptedException e) {
                    // Compute was cancelled or interrupted; exit cleanly
                } catch (Exception e) {
                    if (lifecycle.tryBeginTerminalResponse()) {
                        isDeliveryOwner = true;
                        sendSafeErrorResponse(channel, lifecycle.getRequestId(), e);
                    }
                } finally {
                    if (isDeliveryOwner) {
                        lifecycle.markCompleted();
                        lifecycle.cleanup();
                        if (context.isCloseAfterResponse()) {
                            context.closeQuietly();
                        }
                        context.endRpc(lifecycle);
                    }
                }
            });

            lifecycle.setComputeFuture(future);

        } catch (ServerBusyException e) {
            if (lifecycle.tryBeginTerminalResponse()) {
                try {
                    sendErrorResponseDirect(channel, lifecycle.getRequestId(), ErrorCode.SERVER_BUSY,
                            "Hàng đợi tính toán của máy chủ đã đầy (16 tác vụ). Vui lòng thử lại sau.",
                            Collections.emptyList(), true);
                } finally {
                    lifecycle.markCompleted();
                    lifecycle.cleanup();
                    context.endRpc(lifecycle);
                }
            } else {
                context.endRpc(lifecycle);
            }
        } catch (Exception e) {
            if (lifecycle.tryBeginTerminalResponse()) {
                try {
                    sendSafeErrorResponse(channel, lifecycle.getRequestId(), e);
                } finally {
                    lifecycle.markCompleted();
                    lifecycle.cleanup();
                    context.endRpc(lifecycle);
                }
            } else {
                context.endRpc(lifecycle);
            }
        }
    }

    private void sendErrorResponseDirect(EncryptedChannel channel,
                                         String requestId,
                                         ErrorCode code,
                                         String message,
                                         List<FieldDiagnosticDto> details,
                                         boolean retryable) {
        sendErrorResponseDirect(channel, requestId, code, message, details, retryable, config.getRequestTimeoutMs());
    }

    private void sendErrorResponseDirect(EncryptedChannel channel,
                                         String requestId,
                                         ErrorCode code,
                                         String message,
                                         List<FieldDiagnosticDto> details,
                                         boolean retryable,
                                         long timeoutMs) {
        if (!channel.isOpen()) return;
        try {
            ErrorPayload error = new ErrorPayload(code.name(), message, details, retryable);
            ResponseEnvelope<?> resp = ResponseEnvelope.failure(requestId, error);
            byte[] bytes = BoundedResponseSerializer.serializeResponse(resp);
            WriteDeadlineGuard.writeGuarded(channel, bytes, scheduler, timeoutMs);
        } catch (Exception ignored) {
            try {
                channel.close();
            } catch (IOException ignored2) {}
        }
    }

    private void sendSafeErrorResponse(EncryptedChannel channel, String requestId, Throwable t) {
        // Safe mapping: no stack traces, no internal database details, no secrets
        String safeMsg = "Lỗi máy chủ nội bộ trong quá trình xử lý yêu cầu.";
        sendErrorResponseDirect(channel, requestId, ErrorCode.INTERNAL_ERROR, safeMsg, Collections.emptyList(), false);
    }

    private static String tryExtractTrustworthyRequestId(byte[] frameBytes) {
        try {
            StrictElement elem = StrictJsonParser.parse(frameBytes);
            if (elem.isObject()) {
                StrictObject obj = (StrictObject) elem;
                StrictElement reqIdElem = obj.get("requestId");
                if (reqIdElem != null && reqIdElem.isPrimitive()) {
                    String reqId = ((StrictPrimitive) reqIdElem).asString("requestId");
                    if (reqId != null && reqId.length() == 36) {
                        UUID.fromString(reqId); // Validates UUID v4 syntax
                        return reqId;
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }
}
