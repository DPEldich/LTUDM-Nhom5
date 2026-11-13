package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto;
import com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.protocol.transport.TransportException;
import com.algorithmstudio.util.AppState;
import javafx.application.Platform;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Central Client Session Coordinator (BE-08).
 *
 * Responsibilities:
 * 1. Single entry-point for lifecycle (DISCONNECTED, CONNECTING, AUTHENTICATED, TRIAL_CONNECTED).
 * 2. Strictly non-blocking off-FX application thread operations via bounded background executor.
 * 3. Enforces generation-token epoch safety: late callbacks from previous epochs are rejected.
 * 4. Honest offline state: on disconnect or logout, clears principal and notifies UI listeners.
 * 5. Bounded lifecycle executor avoids accumulating tasks; lazily recreates executor if restarted.
 */
public class ClientSessionCoordinator implements AutoCloseable {

    public enum SessionState {
        DISCONNECTED,
        CONNECTING,
        AUTHENTICATED,
        TRIAL_CONNECTED
    }

    private static final ClientSessionCoordinator INSTANCE = new ClientSessionCoordinator();

    private final Object lock = new Object();
    private ClientTransportConfig transportConfig;
    private ClientAsyncTransport activeTransport;
    private SessionState state = SessionState.DISCONNECTED;
    private PublicProfileDto currentProfile = null;
    private final AtomicLong sessionGeneration = new AtomicLong(1);
    private final List<Consumer<SessionState>> sessionListeners = new CopyOnWriteArrayList<>();


    private ExecutorService lifecycleExecutor;

    private ClientSessionCoordinator() {
        this.transportConfig = loadDefaultConfig();
    }

    public ClientSessionCoordinator(ClientTransportConfig config) {
        Objects.requireNonNull(config, "config cannot be null");
        validateConfig(config);
        this.transportConfig = config;
    }

    public static ClientSessionCoordinator getInstance() {
        return INSTANCE;
    }

    public record LoginTicket(CompletableFuture<PublicProfileDto> future, long generation) {}

    // Reserve cleanup capacity before creating a transport. Every live transport
    // owns one slot until close has finished, so cleanup can never overflow.
    private static final int MAX_LIVE_TRANSPORTS = 32;
    private static final Semaphore TRANSPORT_SLOTS = new Semaphore(MAX_LIVE_TRANSPORTS);
    private static final ThreadPoolExecutor DEDICATED_CLEANUP_EXECUTOR = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(MAX_LIVE_TRANSPORTS),
            r -> { Thread t = new Thread(r, "client-transport-cleanup-daemon"); t.setDaemon(true); return t; },
            new ThreadPoolExecutor.AbortPolicy());
    private static final class TransportLease {
        final CompletableFuture<Void> closed = new CompletableFuture<>();
        boolean closing;
    }
    private final java.util.Map<ClientAsyncTransport, TransportLease> transportLeases = new java.util.IdentityHashMap<>();

    private static boolean isRequestCancellation(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof CancellationException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private synchronized ExecutorService getLifecycleExecutor() {
        if (lifecycleExecutor == null || lifecycleExecutor.isShutdown()) {
            lifecycleExecutor = new ThreadPoolExecutor(
                    2, 4, 60L, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(16),
                    r -> {
                        Thread t = new Thread(r, "client-session-coordinator-worker");
                        t.setDaemon(true);
                        return t;
                    },
                    (r, exec) -> {
                        exec.purge();
                        if (r instanceof FutureTask<?> ft) {
                            ft.cancel(true);
                        }
                        throw new RejectedExecutionException("Coordinator lifecycle executor saturated");
                    }
            );
        }
        return lifecycleExecutor;
    }


    public synchronized ThreadPoolExecutor getLifecycleExecutorForTesting() {
        return (ThreadPoolExecutor) getLifecycleExecutor();
    }

    private static void validateConfig(ClientTransportConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("Cấu hình transport client không được null.");
        }
        if (config.getHost() == null || config.getHost().isBlank()) {
            throw new IllegalArgumentException("Địa chỉ host máy chủ không được để trống.");
        }
        if (config.getPort() <= 0 || config.getPort() > 65535) {
            throw new IllegalArgumentException("Cổng port máy chủ không hợp lệ: " + config.getPort());
        }
        if (config.getServerPublicKeyPin() == null || config.getServerPublicKeyPin().isBlank()) {
            throw new IllegalArgumentException("Mã PIN khóa công khai máy chủ không được để trống.");
        }
    }

    private static ClientTransportConfig loadDefaultConfig() {
        Path clientPropsPath = Files.exists(Paths.get("config/client.properties"))
                ? Paths.get("config/client.properties")
                : (Files.exists(Paths.get("../config/client.properties")) ? Paths.get("../config/client.properties") : null);

        if (clientPropsPath != null) {
            try {
                ClientTransportConfig loaded = ClientTransportConfig.loadFromFile(clientPropsPath);
                validateConfig(loaded);
                return loaded;
            } catch (Exception e) {
                throw new IllegalStateException("Cấu hình client không hợp lệ trong " + clientPropsPath + ": " + e.getMessage(), e);
            }
        }
        throw new IllegalStateException("Không tìm thấy file cấu hình client hợp lệ (config/client.properties).");
    }

    public void configure(ClientTransportConfig config) {
        Objects.requireNonNull(config, "config cannot be null");
        validateConfig(config);
        synchronized (lock) {
            this.transportConfig = config;
            this.currentProfile = null;
            sessionGeneration.incrementAndGet();
            closeTransportUnderLock();
            setStateUnderLock(SessionState.DISCONNECTED);
            syncAppStateUser(null);
        }
    }

    public ClientTransportConfig getConfig() {
        synchronized (lock) {
            return transportConfig;
        }
    }

    public SessionState getSessionState() {
        synchronized (lock) {
            return state;
        }
    }

    public boolean isAuthenticated() {
        synchronized (lock) {
            return state == SessionState.AUTHENTICATED && currentProfile != null;
        }
    }

    public PublicProfileDto getCurrentProfile() {
        synchronized (lock) {
            return currentProfile;
        }
    }

    public long getGeneration() {
        return sessionGeneration.get();
    }

    public void addSessionStateListener(Consumer<SessionState> listener) {
        if (listener != null) {
            sessionListeners.add(listener);
            listener.accept(getSessionState());
        }
    }

    public void removeSessionStateListener(Consumer<SessionState> listener) {
        sessionListeners.remove(listener);
    }

    private void notifySessionListeners(SessionState newState) {
        for (Consumer<SessionState> listener : sessionListeners) {
            try {
                if (Platform.isFxApplicationThread()) {
                    listener.accept(getSessionState());
                } else {
                    try {
                        Platform.runLater(() -> listener.accept(getSessionState()));
                    } catch (IllegalStateException notFxInitialized) {
                        listener.accept(getSessionState());
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void setStateUnderLock(SessionState newState) {
        if (this.state != newState) {
            this.state = newState;
            notifySessionListeners(newState);
        }
    }

    private ClientAsyncTransport getOrCreateTransportUnderLock() {
        if (activeTransport == null) {
            if (!TRANSPORT_SLOTS.tryAcquire()) {
                throw new RejectedExecutionException("Đang đóng các kết nối cũ. Vui lòng thử lại sau.");
            }
            try {
                activeTransport = new ClientAsyncTransport(transportConfig);
                transportLeases.put(activeTransport, new TransportLease());
            } catch (RuntimeException | Error failure) {
                TRANSPORT_SLOTS.release();
                throw failure;
            }
        }
        return activeTransport;
    }

    private CompletableFuture<Void> closeTransportSafely(ClientAsyncTransport transportToClose) {
        if (transportToClose == null) return CompletableFuture.completedFuture(null);
        final TransportLease lease;
        synchronized (lock) {
            lease = transportLeases.get(transportToClose);
            if (lease == null) return CompletableFuture.completedFuture(null);
            if (lease.closing) return lease.closed;
            lease.closing = true;
        }
        // The static executor is never shut down; admission reserves its capacity.
        DEDICATED_CLEANUP_EXECUTOR.execute(() -> {
            Throwable failure = null;
            try { transportToClose.close(); } catch (Throwable ex) { failure = ex; }
            finally {
                synchronized (lock) { transportLeases.remove(transportToClose); }
                TRANSPORT_SLOTS.release();
            }
            if (failure == null) lease.closed.complete(null);
            else lease.closed.completeExceptionally(failure);
        });
        return lease.closed;
    }

    private void closeActiveTransportOnlyUnderLock() {
        if (activeTransport != null) {
            ClientAsyncTransport toClose = activeTransport;
            activeTransport = null;
            closeTransportSafely(toClose);
        }
    }

    private void closeTransportUnderLock() {
        if (activeTransport != null) {
            ClientAsyncTransport toClose = activeTransport;
            activeTransport = null;
            sessionGeneration.incrementAndGet();
            closeTransportSafely(toClose);
        }
    }

    /**
     * Executes real remote authentication login over encrypted TCP, returning an operation-scoped ticket.
     * Captures the exact generation assigned under lock; never assumes epoch+1.
     */
    public LoginTicket loginWithTicket(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return new LoginTicket(CompletableFuture.failedFuture(
                    new IllegalArgumentException("Username và password không được để trống.")), -1);
        }

        final long gen;
        final ClientAsyncTransport transport;
        synchronized (lock) {
            // Close any existing transport to ensure fresh session keys and fresh epoch
            closeTransportUnderLock();
            gen = sessionGeneration.incrementAndGet();
            setStateUnderLock(SessionState.CONNECTING);
            try {
                transport = getOrCreateTransportUnderLock();
            } catch (RejectedExecutionException failure) {
                currentProfile = null;
                setStateUnderLock(SessionState.DISCONNECTED);
                syncAppStateUser(null);
                return new LoginTicket(CompletableFuture.failedFuture(failure), gen);
            }
        }

        LoginRequestDto loginDto = new LoginRequestDto(username.trim(), password);
        RequestEnvelope<LoginRequestDto> req = RequestEnvelope.of(OperationType.AUTH_LOGIN, loginDto);

        CompletableFuture<PublicProfileDto> future = transport.<AuthProfileResponseDto>send(req, OperationType.AUTH_LOGIN)
                .thenApply(resp -> {
                    if (!resp.isOk() || resp.getData() == null) {
                        String errMsg = resp.getError() != null ? resp.getError().getMessage() : "Đăng nhập thất bại.";
                        ErrorCode errCode = null;
                        if (resp.getError() != null && resp.getError().getCode() != null) {
                            try {
                                errCode = ErrorCode.valueOf(resp.getError().getCode());
                            } catch (Exception ignored) {}
                        }
                        throw new CompletionException(new ProtocolSyntaxException(
                                errCode != null ? errCode : ErrorCode.INVALID_CREDENTIALS, errMsg));
                    }

                    PublicProfileDto profile = resp.getData().getProfile();
                    synchronized (lock) {
                        if (gen == sessionGeneration.get() && transport == this.activeTransport) {
                            this.currentProfile = profile;
                            setStateUnderLock(SessionState.AUTHENTICATED);
                            syncAppStateUser(profile);
                        } else {
                            throw new CompletionException(new CancellationException("Phiên đăng nhập đã bị hủy hoặc thay đổi."));
                        }
                    }
                    return profile;
                })
                .exceptionally(ex -> {
                    synchronized (lock) {
                        if (gen == sessionGeneration.get() && transport == this.activeTransport) {
                            this.currentProfile = null;
                            setStateUnderLock(SessionState.DISCONNECTED);
                            closeTransportUnderLock();
                            syncAppStateUser(null);
                        }
                    }
                    if (ex instanceof CompletionException ce) {
                        throw ce;
                    }
                    throw new CompletionException(ex);
                });

        return new LoginTicket(future, gen);
    }

    /**
     * Executes real remote authentication login over encrypted TCP.
     * Completes off FX thread; clears temporary credentials; never caches plaintext password.
     */
    public CompletableFuture<PublicProfileDto> login(String username, String password) {
        return loginWithTicket(username, password).future();
    }

    /**
     * Executes user registration over encrypted TCP.
     * Invariant: Registration does NOT autologin. Returns PublicProfileDto without caching password.
     */
    public CompletableFuture<PublicProfileDto> register(RegisterRequestDto reqDto) {
        Objects.requireNonNull(reqDto, "reqDto cannot be null");

        final ClientAsyncTransport transport;
        synchronized (lock) {
            transport = getOrCreateTransportUnderLock();
        }

        RequestEnvelope<RegisterRequestDto> req = RequestEnvelope.of(OperationType.AUTH_REGISTER, reqDto);
        return transport.<AuthProfileResponseDto>send(req, OperationType.AUTH_REGISTER)
                .thenApply(resp -> {
                    if (!resp.isOk() || resp.getData() == null) {
                        String errMsg = resp.getError() != null ? resp.getError().getMessage() : "Đăng ký thất bại.";
                        ErrorCode errCode = null;
                        if (resp.getError() != null && resp.getError().getCode() != null) {
                            try {
                                errCode = ErrorCode.valueOf(resp.getError().getCode());
                            } catch (Exception ignored) {}
                        }
                        throw new CompletionException(new ProtocolSyntaxException(
                                errCode != null ? errCode : ErrorCode.VALIDATION_FAILED, errMsg,
                                resp.getError() != null ? resp.getError().getDetails() : null));
                    }
                    return resp.getData().getProfile();
                });
    }

    /**
     * Updates user profile (fullName, gender, dob). Username remains immutable.
     */
    public CompletableFuture<PublicProfileDto> updateProfile(ProfileUpdateRequestDto reqDto) {
        Objects.requireNonNull(reqDto, "reqDto cannot be null");

        final ClientAsyncTransport transport;
        final long gen;
        synchronized (lock) {
            if (!isAuthenticated()) {
                return CompletableFuture.failedFuture(new ProtocolSyntaxException(
                        ErrorCode.UNAUTHENTICATED, "Yêu cầu đăng nhập trước khi cập nhật hồ sơ."));
            }
            transport = activeTransport;
            gen = sessionGeneration.get();
        }

        RequestEnvelope<ProfileUpdateRequestDto> req = RequestEnvelope.of(OperationType.PROFILE_UPDATE, reqDto);
        CompletableFuture<PublicProfileDto> deliveryFuture = new CompletableFuture<>();
        CompletableFuture<ResponseEnvelope<AuthProfileResponseDto>> rawFuture =
                transport.send(req, OperationType.PROFILE_UPDATE);

        rawFuture.whenComplete((resp, ex) -> {
            synchronized (lock) {
                if (gen != sessionGeneration.get() || transport != this.activeTransport || state != SessionState.AUTHENTICATED) {
                    deliveryFuture.completeExceptionally(new CancellationException(
                            "Phiên làm việc đã thay đổi hoặc đã đăng xuất; cập nhật hồ sơ cũ bị hủy."));
                    return;
                }

                if (ex != null) {
                    deliveryFuture.completeExceptionally(ex);
                    return;
                }

                if (!resp.isOk() || resp.getData() == null) {
                    String errMsg = resp.getError() != null ? resp.getError().getMessage() : "Cập nhật hồ sơ thất bại.";
                    ErrorCode errCode = null;
                    if (resp.getError() != null && resp.getError().getCode() != null) {
                        try {
                            errCode = ErrorCode.valueOf(resp.getError().getCode());
                        } catch (Exception ignored) {}
                    }
                    deliveryFuture.completeExceptionally(new ProtocolSyntaxException(
                            errCode != null ? errCode : ErrorCode.VALIDATION_FAILED, errMsg));
                    return;
                }

                PublicProfileDto updated = resp.getData().getProfile();
                this.currentProfile = updated;
                syncAppStateUser(updated);
                deliveryFuture.complete(updated);
            }
        });

        deliveryFuture.whenComplete((r, ex) -> {
            if (deliveryFuture.isCancelled() && !rawFuture.isDone()) {
                rawFuture.cancel(true);
            }
        });

        return deliveryFuture;
    }

    /**
     * Asynchronously logs out the active user, sends AUTH_LOGOUT ACK request, and cleanly closes transport.
     * Promptly closes off FX thread even if an RPC is already in flight.
     */
    /**
     * Verifies current password read-only over encrypted TCP.
     * Authenticated and bound to current session epoch. Does NOT mutate session or credentials.
     */
    public CompletableFuture<SuccessResponseDto> verifyPassword(PasswordVerifyRequestDto reqDto) {
        Objects.requireNonNull(reqDto, "reqDto cannot be null");

        final ClientAsyncTransport transport;
        final long gen;
        synchronized (lock) {
            if (!isAuthenticated()) {
                return CompletableFuture.failedFuture(new ProtocolSyntaxException(
                        ErrorCode.UNAUTHENTICATED, "Yêu cầu đăng nhập trước khi xác thực mật khẩu."));
            }
            transport = activeTransport;
            gen = sessionGeneration.get();
        }

        RequestEnvelope<PasswordVerifyRequestDto> req = RequestEnvelope.of(OperationType.PASSWORD_VERIFY, reqDto);
        CompletableFuture<SuccessResponseDto> deliveryFuture = new CompletableFuture<>();
        CompletableFuture<ResponseEnvelope<SuccessResponseDto>> rawFuture =
                transport.send(req, OperationType.PASSWORD_VERIFY);

        rawFuture.whenComplete((resp, ex) -> {
            synchronized (lock) {
                if (gen != sessionGeneration.get() || transport != this.activeTransport || state != SessionState.AUTHENTICATED) {
                    deliveryFuture.completeExceptionally(new CancellationException(
                            "Phiên làm việc đã thay đổi hoặc đã đăng xuất; yêu cầu kiểm tra mật khẩu bị hủy."));
                    return;
                }

                if (ex != null) {
                    deliveryFuture.completeExceptionally(ex);
                    return;
                }

                if (!resp.isOk() || resp.getData() == null || !resp.getData().isSuccess()) {
                    String errMsg = resp.getError() != null ? resp.getError().getMessage()
                            : (resp.getData() != null && !resp.getData().isSuccess()
                            ? "Xác thực mật khẩu không thành công."
                            : "Xác thực mật khẩu thất bại.");
                    ErrorCode errCode = null;
                    if (resp.getError() != null && resp.getError().getCode() != null) {
                        try {
                            errCode = ErrorCode.valueOf(resp.getError().getCode());
                        } catch (Exception ignored) {}
                    }
                    deliveryFuture.completeExceptionally(new ProtocolSyntaxException(
                            errCode != null ? errCode : ErrorCode.VALIDATION_FAILED, errMsg,
                            resp.getError() != null ? resp.getError().getDetails() : null));
                    return;
                }

                deliveryFuture.complete(resp.getData());
            }
        });

        deliveryFuture.whenComplete((r, ex) -> {
            if (deliveryFuture.isCancelled() && !rawFuture.isDone()) {
                rawFuture.cancel(true);
            }
        });

        return deliveryFuture;
    }

    /**
     * Changes current password to new password over encrypted TCP.
     * Authenticated and bound to current session epoch. Current session is retained, other sessions invalidated.
     */
    public CompletableFuture<SuccessResponseDto> changePassword(PasswordChangeRequestDto reqDto) {
        Objects.requireNonNull(reqDto, "reqDto cannot be null");

        final ClientAsyncTransport transport;
        final long gen;
        synchronized (lock) {
            if (!isAuthenticated()) {
                return CompletableFuture.failedFuture(new ProtocolSyntaxException(
                        ErrorCode.UNAUTHENTICATED, "Yêu cầu đăng nhập trước khi đổi mật khẩu."));
            }
            transport = activeTransport;
            gen = sessionGeneration.get();
        }

        RequestEnvelope<PasswordChangeRequestDto> req = RequestEnvelope.of(OperationType.PASSWORD_CHANGE, reqDto);
        CompletableFuture<SuccessResponseDto> deliveryFuture = new CompletableFuture<>();
        CompletableFuture<ResponseEnvelope<SuccessResponseDto>> rawFuture =
                transport.send(req, OperationType.PASSWORD_CHANGE);

        rawFuture.whenComplete((resp, ex) -> {
            synchronized (lock) {
                if (gen != sessionGeneration.get() || transport != this.activeTransport || state != SessionState.AUTHENTICATED) {
                    deliveryFuture.completeExceptionally(new CancellationException(
                            "Phiên làm việc đã thay đổi hoặc đã đăng xuất; yêu cầu đổi mật khẩu bị hủy."));
                    return;
                }

                if (ex != null) {
                    deliveryFuture.completeExceptionally(ex);
                    return;
                }

                if (!resp.isOk() || resp.getData() == null || !resp.getData().isSuccess()) {
                    String errMsg = resp.getError() != null ? resp.getError().getMessage()
                            : (resp.getData() != null && !resp.getData().isSuccess()
                            ? "Đổi mật khẩu không thành công từ máy chủ."
                            : "Đổi mật khẩu thất bại.");
                    ErrorCode errCode = null;
                    if (resp.getError() != null && resp.getError().getCode() != null) {
                        try {
                            errCode = ErrorCode.valueOf(resp.getError().getCode());
                        } catch (Exception ignored) {}
                    }
                    deliveryFuture.completeExceptionally(new ProtocolSyntaxException(
                            errCode != null ? errCode : ErrorCode.VALIDATION_FAILED, errMsg,
                            resp.getError() != null ? resp.getError().getDetails() : null));
                    return;
                }

                deliveryFuture.complete(resp.getData());
            }
        });

        deliveryFuture.whenComplete((r, ex) -> {
            if (deliveryFuture.isCancelled() && !rawFuture.isDone()) {
                rawFuture.cancel(true);
            }
        });

        return deliveryFuture;
    }

    public CompletableFuture<Void> logout() {
        final ClientAsyncTransport transport;
        final long gen;
        synchronized (lock) {
            gen = sessionGeneration.incrementAndGet();
            this.currentProfile = null;
            setStateUnderLock(SessionState.DISCONNECTED);
            syncAppStateUser(null);
            transport = activeTransport;
            activeTransport = null;
        }

        if (transport == null) {
            return CompletableFuture.completedFuture(null);
        }

        CompletableFuture<Void> logoutFuture = new CompletableFuture<>();
        try {
            getLifecycleExecutor().submit(() -> {
                try {
                    RequestEnvelope<EmptyPayloadDto> req = RequestEnvelope.of(OperationType.AUTH_LOGOUT, new EmptyPayloadDto());
                    try {
                        transport.<EmptyPayloadDto>send(req, OperationType.AUTH_LOGOUT).get(1000, TimeUnit.MILLISECONDS);
                    } catch (Throwable ignored) {
                    }
                } finally {
                    closeTransportSafely(transport).whenComplete((ignored, error) -> {
                        if (error == null) logoutFuture.complete(null);
                        else logoutFuture.completeExceptionally(error);
                    });
                }
            });
        } catch (RejectedExecutionException rex) {
            closeTransportSafely(transport).whenComplete((ignored, error) -> {
                if (error == null) logoutFuture.complete(null);
                else logoutFuture.completeExceptionally(error);
            });
        }
        return logoutFuture;
    }

    /**
     * Enters trial session: closes any existing authenticated session, increments generation epoch,
     * and switches AppState to TRIAL without setting a user/profile.
     */
    public void enterTrial() {
        synchronized (lock) {
            closeTransportUnderLock();
            sessionGeneration.incrementAndGet();
            this.currentProfile = null;
            setStateUnderLock(SessionState.DISCONNECTED);
            AppState.getInstance().enterTrial();
        }
    }

    /**
     * Exits trial session: cleanly closes transport, increments generation epoch,
     * and resets AppState to LOGIN.
     */
    public void exitTrial() {
        synchronized (lock) {
            closeTransportUnderLock();
            sessionGeneration.incrementAndGet();
            this.currentProfile = null;
            setStateUnderLock(SessionState.DISCONNECTED);
            AppState.getInstance().exitToLogin();
        }
    }

    /**
     * Returns true if the operation is permitted without authentication in Trial mode.
     */
    public static boolean isTrialAllowedOperation(OperationType op) {
        if (op == null) return false;
        return op == OperationType.PING
                || op == OperationType.GRAPH_VALIDATE
                || op == OperationType.GRAPH_SOLVE
                || op == OperationType.CPU_VALIDATE
                || op == OperationType.CPU_SCHEDULE
                || op == OperationType.DATASET_LIST;
    }

    /**
     * Submits an asynchronous typed request envelope via the coordinator's transport.
     * Enforces authentication invariant (or Trial allowlist), generation check, and forwards cancellation.
     */
    public <T> CompletableFuture<ResponseEnvelope<T>> send(RequestEnvelope<?> request, OperationType expectedOp) {
        Objects.requireNonNull(request, "request cannot be null");
        Objects.requireNonNull(expectedOp, "expectedOp cannot be null");

        final ClientAsyncTransport transport;
        final long gen;
        final boolean isTrial;
        synchronized (lock) {
            isTrial = !isAuthenticated() && state != SessionState.CONNECTING
                    && AppState.getInstance().isTrial();
            boolean trialAllowed = isTrial
                    && OperationType.fromString(request.getOperation()) == expectedOp
                    && isTrialAllowedOperation(expectedOp);
            if (!isAuthenticated() && !trialAllowed) {
                return CompletableFuture.failedFuture(new ProtocolSyntaxException(
                        ErrorCode.UNAUTHENTICATED, "Yêu cầu đăng nhập để thực hiện thao tác qua máy chủ."));
            }
            if (activeTransport == null) {
                if (trialAllowed) {
                    try {
                        transport = getOrCreateTransportUnderLock();
                    } catch (RejectedExecutionException failure) {
                        return CompletableFuture.failedFuture(failure);
                    }
                } else {
                    return CompletableFuture.failedFuture(new TransportException("Mất kết nối mạng đến máy chủ."));
                }
            } else {
                transport = activeTransport;
            }
            gen = sessionGeneration.get();
        }

        CompletableFuture<ResponseEnvelope<T>> deliveryFuture = new CompletableFuture<>();
        CompletableFuture<ResponseEnvelope<T>> rawFuture = transport.send(request, expectedOp);

        rawFuture.whenComplete((resp, ex) -> {
            synchronized (lock) {
                if (gen != sessionGeneration.get() || transport != this.activeTransport || (!isTrial && state != SessionState.AUTHENTICATED)) {
                    deliveryFuture.completeExceptionally(new CancellationException(
                            "Phiên làm việc đã thay đổi hoặc đã đăng xuất; phản hồi cũ bị loại bỏ."));
                    return;
                }

                if (ex != null) {
                    // A frame may cancel its own request while the authenticated
                    // session remains valid. Do not tear down the shared transport
                    // for that local cancellation; the transport keeps the
                    // authenticated channel and discards the late response.
                    boolean requestCancellation = isRequestCancellation(ex);
                    if (!requestCancellation && !isTrial) {
                        this.currentProfile = null;
                        setStateUnderLock(SessionState.DISCONNECTED);
                        syncAppStateUser(null);
                        closeTransportUnderLock();
                    } else if (!requestCancellation) {
                        setStateUnderLock(SessionState.DISCONNECTED);
                        closeActiveTransportOnlyUnderLock();
                    }
                    deliveryFuture.completeExceptionally(ex);
                } else {
                    if (!isTrial && resp != null && !resp.isOk() && resp.getError() != null
                            && ErrorCode.UNAUTHENTICATED.name().equals(resp.getError().getCode())) {
                        this.currentProfile = null;
                        setStateUnderLock(SessionState.DISCONNECTED);
                        syncAppStateUser(null);
                        closeTransportUnderLock();
                    }
                    if (isTrial) {
                        setStateUnderLock(SessionState.TRIAL_CONNECTED);
                    }
                    deliveryFuture.complete(resp);
                }
            }
        });

        deliveryFuture.whenComplete((r, ex) -> {
            if (deliveryFuture.isCancelled() && !rawFuture.isDone()) {
                rawFuture.cancel(true);
            }
        });

        return deliveryFuture;
    }

    /** Checks the draft's principal and starts its non-blocking request under the same session lock. */
    public <T> CompletableFuture<T> forAuthenticatedUser(String userId,
            java.util.function.Supplier<CompletableFuture<T>> request) {
        synchronized (lock) {
            if (state != SessionState.AUTHENTICATED || currentProfile == null
                    || !Objects.equals(userId, currentProfile.getUserId())) {
                return CompletableFuture.failedFuture(new ProtocolSyntaxException(ErrorCode.UNAUTHENTICATED,
                        "Đăng nhập lại đúng tài khoản đã mở bản nháp để lưu tiếp."));
            }
            return request.get();
        }
    }

    private void syncAppStateUser(PublicProfileDto profile) {
        AppState.getInstance().setCurrentProfile(profile);
    }

    @Override
    public void close() {
        synchronized (lock) {
            closeTransportUnderLock();
            setStateUnderLock(SessionState.DISCONNECTED);
            this.currentProfile = null;
            syncAppStateUser(null);
        }
        synchronized (this) {
            if (lifecycleExecutor != null && !lifecycleExecutor.isShutdown()) {
                lifecycleExecutor.shutdown();
                lifecycleExecutor = null;
            }
        }
    }
}
