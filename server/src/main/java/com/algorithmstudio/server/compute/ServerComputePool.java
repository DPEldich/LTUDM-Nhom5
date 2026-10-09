package com.algorithmstudio.server.compute;

import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded compute worker pool for CPU and graph algorithms (PROTOCOL_V1 §1, §6.1).
 *
 * Invariants:
 * 1. Fixed worker thread count (default 4; configurable 2 for low RAM).
 * 2. Bounded work queue (default 16; configurable).
 * 3. Never spawns unbounded cached threads or per-request threads.
 * 4. Saturated queue throws ServerBusyException mapped to ErrorCode.SERVER_BUSY.
 * 5. Idle connections never consume compute workers.
 */
public final class ServerComputePool implements AutoCloseable {

    private final ThreadPoolExecutor executor;
    private final int workerCount;
    private final int queueCapacity;

    public ServerComputePool(int workerCount, int queueCapacity) {
        if (workerCount <= 0) throw new IllegalArgumentException("workerCount phải > 0: " + workerCount);
        if (queueCapacity <= 0) throw new IllegalArgumentException("queueCapacity phải > 0: " + queueCapacity);

        this.workerCount = workerCount;
        this.queueCapacity = queueCapacity;

        AtomicInteger threadCounter = new AtomicInteger(1);
        ThreadFactory threadFactory = r -> {
            Thread t = new Thread(r, "algovisual-compute-" + threadCounter.getAndIncrement());
            t.setDaemon(true);
            return t;
        };

        BlockingQueue<Runnable> workQueue = new ArrayBlockingQueue<>(queueCapacity);

        RejectedExecutionHandler rejectionHandler = (r, exec) -> {
            throw new ServerBusyException("Hàng đợi tính toán đã đầy (sức chứa " + queueCapacity + " tác vụ).");
        };

        this.executor = new ThreadPoolExecutor(
                workerCount,
                workerCount,
                0L,
                TimeUnit.MILLISECONDS,
                workQueue,
                threadFactory,
                rejectionHandler
        ) {
            @Override
            protected <T> RunnableFuture<T> newTaskFor(Runnable runnable, T value) {
                return new RemovableFutureTask<>(runnable, value, this);
            }

            @Override
            protected <T> RunnableFuture<T> newTaskFor(Callable<T> callable) {
                return new RemovableFutureTask<>(callable, this);
            }
        };
    }

    private static final class RemovableFutureTask<T> extends FutureTask<T> {
        private final ThreadPoolExecutor executor;

        RemovableFutureTask(Runnable runnable, T result, ThreadPoolExecutor executor) {
            super(runnable, result);
            this.executor = executor;
        }

        RemovableFutureTask(Callable<T> callable, ThreadPoolExecutor executor) {
            super(callable);
            this.executor = executor;
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            boolean cancelled = super.cancel(mayInterruptIfRunning);
            executor.remove(this);
            return cancelled;
        }
    }

    public Future<?> submit(Runnable task) {
        Objects.requireNonNull(task, "task cannot be null");
        return executor.submit(task);
    }

    public <T> Future<T> submit(Callable<T> task) {
        Objects.requireNonNull(task, "task cannot be null");
        return executor.submit(task);
    }

    public int getActiveCount() {
        return executor.getActiveCount();
    }

    public int getQueueSize() {
        return executor.getQueue().size();
    }

    public int getWorkerCount() {
        return workerCount;
    }

    public int getQueueCapacity() {
        return queueCapacity;
    }

    public void shutdown() {
        executor.shutdown();
    }

    public void shutdownNow() {
        java.util.List<Runnable> queued = executor.shutdownNow();
        for (Runnable r : queued) {
            if (r instanceof Future<?> f) {
                f.cancel(true);
            }
        }
    }

    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        return executor.awaitTermination(timeout, unit);
    }

    @Override
    public void close() {
        shutdownNow();
    }
}
