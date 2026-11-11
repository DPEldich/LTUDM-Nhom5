package com.algorithmstudio.server;

import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.protocol.crypto.ServerHandshakeHandler;
import com.algorithmstudio.server.algorithm.AlgorithmHandlers;
import com.algorithmstudio.server.algorithm.AlgorithmService;
import com.algorithmstudio.server.auth.AuthHandlers;
import com.algorithmstudio.server.auth.AuthService;
import com.algorithmstudio.server.compute.ServerComputePool;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.connection.ConnectionContext;
import com.algorithmstudio.server.connection.ConnectionRegistry;
import com.algorithmstudio.server.connection.ServerConnectionHandler;
import com.algorithmstudio.server.dataset.DatasetHandlers;
import com.algorithmstudio.server.dataset.DatasetService;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.security.ServerKeyManager;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Real standalone headless AlgoVisual TCP server (PROTOCOL_V1 §1, §6.1).
 *
 * Invariants:
 * 1. Programmatic lifecycle: start() binds server socket (ephemeral port 0 supported), close() is idempotent.
 * 2. Strict separation of accept loop, I/O connection handlers, compute workers, and response writers.
 * 3. Bounded admission: defaults to max 8 connections; overcapacity closes ONLY the new connection.
 * 4. Idle I/O handlers never occupy compute workers.
 * 5. Clean shutdown releases listener, all raw and active connections, executors, and scheduler.
 */
public final class AlgoVisualServer implements AutoCloseable {

    private final ServerConfig config;
    private final ServerKeyManager keyManager;
    private final OperationDispatcher dispatcher;
    private final ConnectionRegistry registry;
    private final ServerComputePool computePool;

    private final ExecutorService ioExecutor;
    private final ExecutorService responseExecutor;
    private final ScheduledExecutorService scheduler;
    private final Set<Socket> pendingHandshakeSockets = ConcurrentHashMap.newKeySet();

    private ServerSocket serverSocket;
    private Thread acceptorThread;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public AlgoVisualServer(ServerConfig config, ServerKeyManager keyManager) {
        this(config, keyManager, new OperationDispatcher(), null);
    }

    public AlgoVisualServer(ServerConfig config, ServerKeyManager keyManager, OperationDispatcher dispatcher) {
        this(config, keyManager, dispatcher, null);
    }

    public AlgoVisualServer(ServerConfig config, ServerKeyManager keyManager, DatabaseConnectionPool dbPool) {
        this(config, keyManager, new OperationDispatcher(), dbPool, null);
    }

    public AlgoVisualServer(ServerConfig config, ServerKeyManager keyManager, DatabaseConnectionPool dbPool, AlgorithmService algorithmService) {
        this(config, keyManager, new OperationDispatcher(), dbPool, algorithmService);
    }

    public AlgoVisualServer(ServerConfig config, ServerKeyManager keyManager, OperationDispatcher dispatcher, DatabaseConnectionPool dbPool) {
        this(config, keyManager, dispatcher, dbPool, null);
    }

    public AlgoVisualServer(ServerConfig config, ServerKeyManager keyManager, OperationDispatcher dispatcher, DatabaseConnectionPool dbPool, AlgorithmService algorithmService) {
        this(config, keyManager, dispatcher, dbPool, algorithmService, null);
    }

    public AlgoVisualServer(ServerConfig config, ServerKeyManager keyManager, OperationDispatcher dispatcher, DatabaseConnectionPool dbPool, AlgorithmService algorithmService, DatasetService datasetService) {
        this(config, keyManager, dispatcher, dbPool, algorithmService, datasetService, null);
    }

    public AlgoVisualServer(ServerConfig config, ServerKeyManager keyManager, OperationDispatcher dispatcher, DatabaseConnectionPool dbPool, AlgorithmService algorithmService, DatasetService datasetService, com.algorithmstudio.server.email.EmailSender emailSender) {
        this(config, keyManager, dispatcher, dbPool, algorithmService, datasetService, null, emailSender);
    }

    public AlgoVisualServer(ServerConfig config, ServerKeyManager keyManager, OperationDispatcher dispatcher, DatabaseConnectionPool dbPool, AlgorithmService algorithmService, DatasetService datasetService, com.algorithmstudio.server.usage.AccountUsageService accountUsageService, com.algorithmstudio.server.email.EmailSender emailSender) {
        this.config = Objects.requireNonNull(config, "config cannot be null");
        this.keyManager = Objects.requireNonNull(keyManager, "keyManager cannot be null");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher cannot be null");

        this.registry = new ConnectionRegistry(config.getMaxConnections());
        this.computePool = new ServerComputePool(config.getComputeWorkers(), config.getComputeQueueCapacity());

        com.algorithmstudio.server.usage.AccountUsageService usageService = accountUsageService;
        if (dbPool != null) {
            AuthService authService = emailSender != null
                    ? new AuthService(dbPool, new com.algorithmstudio.server.persistence.repository.UserRepository(),
                    new com.algorithmstudio.server.auth.PasswordHashService(), new com.algorithmstudio.server.auth.AuthRateLimiter(),
                    new com.algorithmstudio.server.auth.EmailOtpStore(), emailSender)
                    : new AuthService(dbPool);
            AuthHandlers.register(this.dispatcher, authService, this.registry);

            DatasetService dsService = datasetService != null ? datasetService : new DatasetService(dbPool);
            DatasetHandlers.register(this.dispatcher, dsService);

            if (usageService == null) {
                usageService = new com.algorithmstudio.server.usage.AccountUsageService(dbPool);
            }
            com.algorithmstudio.server.usage.UsageHandlers.register(this.dispatcher, usageService);
        } else if (usageService != null) {
            com.algorithmstudio.server.usage.UsageHandlers.register(this.dispatcher, usageService);
        }

        // Production algorithm registration with real server-owned headless core (BE-07)
        AlgorithmService finalAlgoService = algorithmService != null
                ? algorithmService
                : (usageService != null ? new AlgorithmService(usageService) : new AlgorithmService());
        AlgorithmHandlers.register(this.dispatcher, finalAlgoService);

        // Dedicated bounded I/O thread pool sized to max connections + 2 for handshake transitions
        int maxIoQueue = config.getMaxConnections() + 8;
        this.ioExecutor = new ThreadPoolExecutor(
                config.getMaxConnections() + 2,
                config.getMaxConnections() + 2,
                60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(maxIoQueue),
                r -> {
                    Thread t = new Thread(r, "algovisual-io-worker");
                    t.setDaemon(true);
                    return t;
                },
                new ThreadPoolExecutor.AbortPolicy()
        );

        // Dedicated bounded response/writer thread pool ensuring timeout writers never starve behind reader loops
        int responseThreads = Math.max(4, config.getMaxConnections());
        int responseQueueCap = config.getMaxConnections() * 2;
        this.responseExecutor = new ThreadPoolExecutor(
                responseThreads,
                responseThreads,
                60L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(responseQueueCap),
                r -> {
                    Thread t = new Thread(r, "algovisual-response-writer");
                    t.setDaemon(true);
                    return t;
                },
                new ThreadPoolExecutor.AbortPolicy()
        );

        // Bounded scheduler for timeouts and deadlines
        ScheduledThreadPoolExecutor sched = new ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, "algovisual-server-scheduler");
            t.setDaemon(true);
            return t;
        });
        sched.setRemoveOnCancelPolicy(true);
        this.scheduler = sched;
    }

    /**
     * Starts listening and accepting connections.
     */
    public synchronized void start() throws IOException {
        if (closed.get()) {
            throw new IllegalStateException("Không thể khởi động lại AlgoVisualServer đã đóng.");
        }
        if (running.get()) {
            return;
        }

        InetAddress bindAddr = InetAddress.getByName(config.getHost());
        this.serverSocket = new ServerSocket(config.getPort(), 50, bindAddr);
        this.running.set(true);

        this.acceptorThread = new Thread(this::acceptLoop, "algovisual-acceptor");
        this.acceptorThread.setDaemon(true);
        this.acceptorThread.start();
    }

    private void acceptLoop() {
        while (running.get() && !serverSocket.isClosed()) {
            Socket socket;
            try {
                socket = serverSocket.accept();
            } catch (IOException e) {
                if (!running.get() || serverSocket.isClosed()) {
                    break;
                }
                continue;
            }

            // Admission check: reserve slot immediately upon accept
            if (!registry.tryAcquireSlot()) {
                // Gracefully reject overcapacity by closing only this new connection
                try {
                    socket.close();
                } catch (IOException ignored) {}
                continue;
            }

            // Track raw socket before submitting to executor to prevent races/leaks
            pendingHandshakeSockets.add(socket);
            try {
                ioExecutor.execute(() -> handleIncomingSocket(socket));
            } catch (RejectedExecutionException ree) {
                pendingHandshakeSockets.remove(socket);
                registry.releaseSlot();
                try {
                    socket.close();
                } catch (IOException ignored) {}
            }
        }
    }

    private void handleIncomingSocket(Socket socket) {
        boolean registered = false;
        try {
            socket.setSoTimeout(config.getHandshakeTimeoutMs());

            // Perform cryptographic handshake
            EncryptedChannel channel = ServerHandshakeHandler.performHandshake(
                    socket,
                    keyManager.getPrivateKey(),
                    keyManager.getPublicKeyDer(),
                    config.getHandshakeTimeoutMs()
            );

            ConnectionContext context = new ConnectionContext(channel.getSessionId(), channel, socket);
            registry.registerSession(channel.getSessionId(), context);
            registered = true;
            pendingHandshakeSockets.remove(socket);

            // Run connection handler on I/O thread with dedicated responseExecutor
            ServerConnectionHandler handler = new ServerConnectionHandler(
                    context,
                    config,
                    dispatcher,
                    computePool,
                    scheduler,
                    registry,
                    responseExecutor
            );
            handler.run();

        } catch (Exception e) {
            try {
                socket.close();
            } catch (IOException ignored) {}
            if (!registered) {
                registry.releaseSlot();
            }
        } finally {
            pendingHandshakeSockets.remove(socket);
        }
    }

    public int getPort() {
        if (serverSocket == null || serverSocket.isClosed()) {
            return -1;
        }
        return serverSocket.getLocalPort();
    }

    public boolean isRunning() {
        return running.get() && serverSocket != null && !serverSocket.isClosed();
    }

    public ServerConfig getConfig() {
        return config;
    }

    public ServerKeyManager getKeyManager() {
        return keyManager;
    }

    public OperationDispatcher getDispatcher() {
        return dispatcher;
    }

    public ConnectionRegistry getRegistry() {
        return registry;
    }

    public ServerComputePool getComputePool() {
        return computePool;
    }

    public void registerAuthHandlers(DatabaseConnectionPool dbPool) {
        Objects.requireNonNull(dbPool, "dbPool cannot be null");
        AuthService authService = new AuthService(dbPool);
        AuthHandlers.register(this.dispatcher, authService, this.registry);
    }

    public void registerAuthHandlers(AuthService authService) {
        Objects.requireNonNull(authService, "authService cannot be null");
        AuthHandlers.register(this.dispatcher, authService, this.registry);
    }

    public void registerAlgorithmHandlers() {
        AlgorithmHandlers.register(this.dispatcher, new AlgorithmService());
    }

    public void registerAlgorithmHandlers(AlgorithmService algorithmService) {
        Objects.requireNonNull(algorithmService, "algorithmService cannot be null");
        AlgorithmHandlers.register(this.dispatcher, algorithmService);
    }

    @Override
    public synchronized void close() {
        if (closed.compareAndSet(false, true)) {
            running.set(false);

            if (serverSocket != null) {
                try {
                    serverSocket.close();
                } catch (IOException ignored) {}
            }

            if (acceptorThread != null) {
                acceptorThread.interrupt();
            }

            // Close all pending raw handshake sockets immediately before waiting
            for (Socket s : pendingHandshakeSockets) {
                try {
                    s.close();
                } catch (IOException ignored) {}
            }
            pendingHandshakeSockets.clear();

            // Close all active connection channels
            registry.closeAll();

            // Shutdown executors
            ioExecutor.shutdownNow();
            responseExecutor.shutdownNow();
            computePool.close();
            scheduler.shutdownNow();

            try {
                ioExecutor.awaitTermination(200, TimeUnit.MILLISECONDS);
                responseExecutor.awaitTermination(200, TimeUnit.MILLISECONDS);
                scheduler.awaitTermination(200, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
