package com.algorithmstudio.protocol.transport;

import com.algorithmstudio.protocol.codec.ProtocolJsonCodec;
import com.algorithmstudio.protocol.crypto.ClientHandshakeHandler;
import com.algorithmstudio.protocol.crypto.CryptoException;
import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.protocol.dto.auth.PingRequestDto;
import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ProtocolException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reusable plain Java asynchronous client transport (PROTOCOL_V1 §4, §5.2, §5.3).
 *
 * Invariants:
 * 1. Worker thread does not block caller or JavaFX Application Thread.
 * 2. Exactly one in-flight RPC per channel with a bounded queue (default 8).
 * 3. Queue-full yields explicit failure (fails CompletableFuture immediately).
 * 4. Mismatched requestId or operation closes connection and fails all affected requests.
 * 5. Generation/epoch counter isolates reconnection cycles: stale work is dropped, not replayed on fresh sessions.
 * 6. Request cancellation compares PendingRpc identity (==); cancelling an in-flight
 *    request on an established channel only suppresses its result so authentication survives.
 *    Cancellation during connection setup closes the unfinished connection promptly.
 * 7. Synchronized send-vs-close prevents stranded futures.
 * 8. Total monotonic RPC deadline closes socket for blocked writes or slow drips with atomic disarm.
 * 9. Fresh handshake and fresh AES session keys generated on every connection (never reused).
 * 10. Non-blocking caller close (<300ms) releases all sockets, executor, and scheduler promptly.
 */
public final class ClientAsyncTransport implements AutoCloseable {

    private final ClientTransportConfig config;
    private final BlockingQueue<PendingRpc<?>> requestQueue;
    private final ExecutorService workerExecutor;
    private final ScheduledExecutorService scheduler;

    private final Object stateLock = new Object();
    private boolean closed = false;
    private long currentEpoch = 1;

    private EncryptedChannel activeChannel = null;
    private Socket connectingSocket = null;
    private PendingRpc<?> currentInFlightRpc = null;

    private static final class PendingRpc<T> {
        final RequestEnvelope<?> request;
        final OperationType expectedOp;
        final CompletableFuture<ResponseEnvelope<T>> future;
        final long epoch;

        PendingRpc(RequestEnvelope<?> request,
                   OperationType expectedOp,
                   CompletableFuture<ResponseEnvelope<T>> future,
                   long epoch) {
            this.request = request;
            this.expectedOp = expectedOp;
            this.future = future;
            this.epoch = epoch;
        }
    }

    public ClientAsyncTransport(ClientTransportConfig config) {
        this.config = Objects.requireNonNull(config, "config cannot be null");
        this.requestQueue = new ArrayBlockingQueue<>(config.getQueueCapacity());

        this.workerExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "algovisual-client-transport");
            t.setDaemon(true);
            return t;
        });

        ScheduledThreadPoolExecutor sched = new ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, "algovisual-client-watchdog");
            t.setDaemon(true);
            return t;
        });
        sched.setRemoveOnCancelPolicy(true);
        this.scheduler = sched;

        this.workerExecutor.submit(this::processQueueLoop);
    }

    /**
     * Submits an asynchronous typed RPC over the encrypted transport.
     * Non-blocking for caller thread / JavaFX.
     *
     * @param request typed request envelope
     * @param expectedOp expected operation type
     * @param <T> response data type
     * @return CompletableFuture completing with response envelope
     */
    @SuppressWarnings("unchecked")
    public <T> CompletableFuture<ResponseEnvelope<T>> send(RequestEnvelope<?> request, OperationType expectedOp) {
        Objects.requireNonNull(request, "request cannot be null");
        Objects.requireNonNull(expectedOp, "expectedOp cannot be null");

        CompletableFuture<ResponseEnvelope<T>> future = new CompletableFuture<>();

        if (!expectedOp.name().equals(request.getOperation())) {
            future.completeExceptionally(new IllegalArgumentException(
                    "Request operation '" + request.getOperation() + "' không khớp với expectedOp '" + expectedOp.name() + "'"));
            return future;
        }

        PendingRpc<T> pending;
        synchronized (stateLock) {
            if (closed) {
                future.completeExceptionally(new IllegalStateException("Client transport đã đóng."));
                return future;
            }

            pending = new PendingRpc<>(request, expectedOp, future, currentEpoch);

            // Wire cancellation: compare exact PendingRpc identity (==)
            future.whenComplete((res, ex) -> {
                if (future.isCancelled()) {
                    handleRpcCancellation(pending);
                }
            });

            // Bounded queue: fail immediately if capacity reached
            boolean accepted = requestQueue.offer(pending);
            if (!accepted) {
                future.completeExceptionally(new IllegalStateException("Hàng đợi client đã đầy (tối đa " +
                        config.getQueueCapacity() + " yêu cầu)."));
            }
        }

        return future;
    }

    /**
     * Convenience method to send a PING request asynchronously.
     */
    public CompletableFuture<ResponseEnvelope<PingResponseDto>> ping() {
        RequestEnvelope<PingRequestDto> request = RequestEnvelope.of(OperationType.PING, new PingRequestDto());
        return send(request, OperationType.PING);
    }

    /**
     * Convenience method to send PING and return data payload directly on success.
     */
    public CompletableFuture<PingResponseDto> pingData() {
        return ping().thenApply(resp -> {
            if (!resp.isOk() || resp.getData() == null) {
                throw new CompletionException(new TransportException(
                        "PING thất bại từ máy chủ: " + (resp.getError() != null ? resp.getError().getMessage() : "unknown")));
            }
            return resp.getData();
        });
    }

    private void handleRpcCancellation(PendingRpc<?> rpc) {
        List<PendingRpc<?>> affected = null;
        Socket sockToClose = null;

        synchronized (stateLock) {
            if (currentInFlightRpc == rpc) {
                if (activeChannel != null && activeChannel.isOpen()) {
                    // Read and discard the response before serving queued work on the shared channel.
                    return;
                }
                // No established session exists yet; cancel its connection setup promptly.
                long failedEpoch = currentEpoch;
                currentEpoch++;
                affected = drainQueueForEpochUnderLock(failedEpoch);
                sockToClose = connectingSocket;
                connectingSocket = null;
                currentInFlightRpc = null;
            } else {
                requestQueue.remove(rpc);
            }
        }

        closeQuietly(sockToClose, null);
        if (affected != null) {
            CancellationException cancellation = new CancellationException("Phiên kết nối bị hủy trong quá trình bắt tay.");
            for (PendingRpc<?> queued : affected) {
                queued.future.completeExceptionally(cancellation);
            }
        }
    }

    private void handleSessionFailure(long failingEpoch, Throwable cause) {
        List<PendingRpc<?>> affected = null;
        Socket sockToClose = null;
        EncryptedChannel chToClose = null;

        synchronized (stateLock) {
            if (currentEpoch == failingEpoch) {
                currentEpoch++;
                affected = drainQueueForEpochUnderLock(failingEpoch);

                sockToClose = connectingSocket;
                connectingSocket = null;
                chToClose = activeChannel;
                activeChannel = null;
                currentInFlightRpc = null;
            }
        }

        closeQuietly(sockToClose, chToClose);

        if (affected != null) {
            for (PendingRpc<?> q : affected) {
                q.future.completeExceptionally(cause);
            }
        }
    }

    private List<PendingRpc<?>> drainQueueForEpochUnderLock(long failingEpoch) {
        List<PendingRpc<?>> affected = new ArrayList<>();
        List<PendingRpc<?>> retained = new ArrayList<>();
        PendingRpc<?> item;
        while ((item = requestQueue.poll()) != null) {
            if (item.epoch <= failingEpoch) {
                affected.add(item);
            } else {
                retained.add(item);
            }
        }
        requestQueue.addAll(retained);
        return affected;
    }

    private void processQueueLoop() {
        while (!Thread.currentThread().isInterrupted()) {
            PendingRpc<?> rpc;
            try {
                rpc = requestQueue.take();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }

            synchronized (stateLock) {
                if (closed) {
                    rpc.future.completeExceptionally(new IllegalStateException("Client transport đã đóng."));
                    drainAllQueueUnderLock();
                    break;
                }
                if (rpc.epoch < currentEpoch || rpc.future.isDone()) {
                    if (!rpc.future.isDone()) {
                        rpc.future.completeExceptionally(new CancellationException("Yêu cầu thuộc phiên cũ đã bị hủy."));
                    }
                    continue;
                }
                currentInFlightRpc = rpc;
            }

            try {
                executeSingleRpc(rpc);
            } finally {
                synchronized (stateLock) {
                    if (currentInFlightRpc == rpc) {
                        currentInFlightRpc = null;
                    }
                }
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void executeSingleRpc(PendingRpc<?> rpc) {
        if (rpc.future.isDone()) {
            return;
        }

        EncryptedChannel channel;
        Socket socket;
        try {
            channel = ensureConnected(rpc.epoch);
            socket = channel.getSocket();
        } catch (Exception e) {
            handleSessionFailure(rpc.epoch, e);
            rpc.future.completeExceptionally(e);
            return;
        }

        if (rpc.future.isDone()) {
            return;
        }

        ClientRpcDeadlineGuard guard = new ClientRpcDeadlineGuard(socket, channel, scheduler, config.getRequestTimeoutMs());
        try {
            // Strict serialization
            byte[] wireBytes = ProtocolJsonCodec.encodeRequest(rpc.request);

            // Guarded write
            channel.write(wireBytes);

            // Read response
            byte[] responseBytes = channel.read();
            if (responseBytes == null) {
                throw new IOException("Máy chủ đã đóng kết nối bất ngờ (EOF).");
            }

            // Strict deserialization
            ResponseEnvelope<?> response = ProtocolJsonCodec.decodeResponse(responseBytes, rpc.expectedOp);

            // Strict correlation validation
            if (!rpc.request.getRequestId().equals(response.getRequestId())) {
                String err = "Mã requestId phản hồi không khớp với yêu cầu: nhận được '" +
                        response.getRequestId() + "', yêu cầu '" + rpc.request.getRequestId() + "'. Kênh bị đóng để bảo mật.";
                TransportException pex = new TransportException(err);
                handleSessionFailure(rpc.epoch, pex);
                rpc.future.completeExceptionally(pex);
                return;
            }

            // Check deadline and atomically disarm guard BEFORE delivering completion
            if (!guard.disarm()) {
                throw new TimeoutException("Thời hạn RPC đơn điệu (monotonic RPC deadline) đã hết (" +
                        config.getRequestTimeoutMs() + "ms). Kết nối bị đóng.");
            }

            // Re-verify epoch under stateLock before committing delivery
            synchronized (stateLock) {
                if (closed || rpc.epoch != currentEpoch) {
                    throw new CancellationException("Phiên kết nối của yêu cầu đã bị hủy hoặc đóng trước khi hoàn tất.");
                }
            }

            ((CompletableFuture) rpc.future).complete(response);

        } catch (Exception e) {
            guard.close();
            handleSessionFailure(rpc.epoch, e);
            rpc.future.completeExceptionally(e);
        } finally {
            guard.close();
        }
    }

    private EncryptedChannel ensureConnected(long expectedEpoch) throws IOException, CryptoException, ProtocolException {
        Socket sockToClose = null;
        EncryptedChannel chToClose = null;

        synchronized (stateLock) {
            if (closed) {
                throw new IllegalStateException("Client transport đã đóng.");
            }
            if (activeChannel != null && activeChannel.isOpen()) {
                if (currentEpoch == expectedEpoch) {
                    return activeChannel;
                }
                chToClose = activeChannel;
                activeChannel = null;
            }
        }
        closeQuietly(sockToClose, chToClose);

        Socket socket = new Socket();
        synchronized (stateLock) {
            if (closed || currentEpoch != expectedEpoch) {
                try { socket.close(); } catch (IOException ignored) {}
                throw new CancellationException("Phiên kết nối đã bị hủy trước khi kết nối.");
            }
            connectingSocket = socket;
        }

        try {
            socket.connect(new InetSocketAddress(config.getHost(), config.getPort()), config.getConnectTimeoutMs());

            synchronized (stateLock) {
                if (closed || currentEpoch != expectedEpoch) {
                    throw new CancellationException("Phiên kết nối đã bị hủy trước khi bắt tay.");
                }
            }

            EncryptedChannel newChannel = ClientHandshakeHandler.performHandshake(
                    socket,
                    config.getServerPublicKeyPin(),
                    config.getHandshakeTimeoutMs()
            );

            socket.setSoTimeout(config.getRequestTimeoutMs());

            synchronized (stateLock) {
                connectingSocket = null;
                if (closed || currentEpoch != expectedEpoch) {
                    try { newChannel.close(); } catch (IOException ignored) {}
                    throw new CancellationException("Phiên kết nối đã bị hủy trong quá trình bắt tay.");
                }
                activeChannel = newChannel;
                return newChannel;
            }
        } catch (Exception e) {
            synchronized (stateLock) {
                if (connectingSocket == socket) {
                    connectingSocket = null;
                }
            }
            try {
                socket.close();
            } catch (IOException ignored) {}
            throw e;
        }
    }

    private static void closeQuietly(Socket sock, EncryptedChannel ch) {
        if (sock != null) {
            try {
                sock.close();
            } catch (IOException ignored) {}
        }
        if (ch != null) {
            try {
                ch.close();
            } catch (IOException ignored) {}
        }
    }

    private void drainAllQueueUnderLock() {
        IllegalStateException ex = new IllegalStateException("Client transport đã đóng.");
        PendingRpc<?> queued;
        while ((queued = requestQueue.poll()) != null) {
            queued.future.completeExceptionally(ex);
        }
    }

    public boolean isConnected() {
        synchronized (stateLock) {
            return activeChannel != null && activeChannel.isOpen();
        }
    }

    public long getGeneration() {
        synchronized (stateLock) {
            return currentEpoch;
        }
    }

    public ClientTransportConfig getConfig() {
        return config;
    }

    @Override
    public void close() {
        List<PendingRpc<?>> queuedToFail = new ArrayList<>();
        PendingRpc<?> activeToFail = null;
        Socket sockToClose = null;
        EncryptedChannel chToClose = null;

        synchronized (stateLock) {
            if (!closed) {
                closed = true;
                currentEpoch++;
                sockToClose = connectingSocket;
                connectingSocket = null;
                chToClose = activeChannel;
                activeChannel = null;
                activeToFail = currentInFlightRpc;
                currentInFlightRpc = null;

                PendingRpc<?> item;
                while ((item = requestQueue.poll()) != null) {
                    queuedToFail.add(item);
                }
            }
        }

        closeQuietly(sockToClose, chToClose);

        IllegalStateException ex = new IllegalStateException("Client transport đã đóng.");
        if (activeToFail != null) {
            activeToFail.future.completeExceptionally(ex);
        }
        for (PendingRpc<?> q : queuedToFail) {
            q.future.completeExceptionally(ex);
        }

        workerExecutor.shutdownNow();
        scheduler.shutdownNow();
    }

    /**
     * Internal monotonic RPC deadline guard modeled after HandshakeDeadlineGuard principles.
     */
    private static final class ClientRpcDeadlineGuard implements AutoCloseable {
        private final Socket socket;
        private final EncryptedChannel channel;
        private final long deadlineNanos;
        private final ScheduledFuture<?> watchdog;
        private final Object guardLock = new Object();
        private boolean disarmed = false;
        private boolean expired = false;
        private boolean closed = false;

        ClientRpcDeadlineGuard(Socket socket, EncryptedChannel channel, ScheduledExecutorService scheduler, long timeoutMs) {
            this.socket = socket;
            this.channel = channel;
            this.deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
            this.watchdog = scheduler.schedule(this::onWatchdogExpiry, timeoutMs, TimeUnit.MILLISECONDS);
        }

        private void onWatchdogExpiry() {
            boolean shouldClose = false;
            synchronized (guardLock) {
                if (!disarmed && !closed && !expired) {
                    expired = true;
                    closed = true;
                    shouldClose = true;
                }
            }
            if (shouldClose) {
                closeSocketAndChannel();
            }
        }

        private void closeSocketAndChannel() {
            if (channel != null) {
                try { channel.close(); } catch (IOException ignored) {}
            }
            if (socket != null) {
                try { socket.close(); } catch (IOException ignored) {}
            }
        }

        public boolean disarm() {
            boolean shouldClose = false;
            synchronized (guardLock) {
                if (expired || closed) {
                    return false;
                }
                long now = System.nanoTime();
                if (now >= deadlineNanos) {
                    expired = true;
                    closed = true;
                    shouldClose = true;
                } else {
                    disarmed = true;
                }
            }
            if (shouldClose) {
                closeSocketAndChannel();
                return false;
            }
            if (watchdog != null) {
                watchdog.cancel(false);
            }
            return true;
        }

        @Override
        public void close() {
            disarm();
        }
    }
}
