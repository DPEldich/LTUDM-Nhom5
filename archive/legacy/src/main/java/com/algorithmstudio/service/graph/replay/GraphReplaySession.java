package com.algorithmstudio.service.graph.replay;

import com.algorithmstudio.service.graph.GraphTrace;
import com.algorithmstudio.service.graph.GraphTraceFrame;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Pure Java, UI-independent replay controller for step-by-step graph simulation.
 * Manages playback lifecycle states (READY, PLAYING, PAUSED, FINISHED, CLOSED),
 * frame navigation, speed display setting, and external clock advancement.
 */
public final class GraphReplaySession implements AutoCloseable {

    private final GraphTrace trace;
    private final int lastFrameIndex;
    private final List<Consumer<GraphReplaySession>> listeners = new CopyOnWriteArrayList<>();

    private GraphReplayState state = GraphReplayState.READY;
    private int currentFrameIndex = 0;
    private GraphReplaySpeed speed = GraphReplaySpeed.NORMAL;
    private boolean closed = false;

    public GraphReplaySession(GraphTrace trace) {
        this.trace = Objects.requireNonNull(trace, "GraphTrace không được null.");
        if (trace.getFrameCount() <= 0) {
            throw new IllegalArgumentException("GraphTrace phải chứa ít nhất 1 frame.");
        }
        this.lastFrameIndex = trace.getFrameCount() - 1;
    }

    private void checkNotClosed() {
        if (closed || state == GraphReplayState.CLOSED) {
            throw new IllegalStateException("Phiên phát lại đã đóng (CLOSED).");
        }
    }

    public synchronized void play() {
        checkNotClosed();
        if (state == GraphReplayState.PLAYING) {
            return;
        }
        if (state == GraphReplayState.FINISHED || currentFrameIndex >= lastFrameIndex) {
            return; // No auto-loop from FINISHED without reset
        }
        state = GraphReplayState.PLAYING;
        notifyListeners();
    }

    public synchronized void resume() {
        play();
    }

    public synchronized void pause() {
        checkNotClosed();
        if (state == GraphReplayState.PLAYING) {
            state = GraphReplayState.PAUSED;
            notifyListeners();
        }
    }

    public synchronized GraphTraceFrame stepNext() {
        checkNotClosed();
        if (state == GraphReplayState.PLAYING) {
            state = GraphReplayState.PAUSED;
        }
        if (currentFrameIndex < lastFrameIndex) {
            currentFrameIndex++;
            if (currentFrameIndex == lastFrameIndex) {
                state = GraphReplayState.FINISHED;
            } else {
                state = GraphReplayState.PAUSED;
            }
        }
        notifyListeners();
        return getCurrentFrame();
    }

    public synchronized GraphTraceFrame stepPrevious() {
        checkNotClosed();
        if (state == GraphReplayState.PLAYING) {
            state = GraphReplayState.PAUSED;
        }
        if (currentFrameIndex > 0) {
            currentFrameIndex--;
            if (currentFrameIndex == 0) {
                state = GraphReplayState.READY;
            } else {
                state = GraphReplayState.PAUSED;
            }
        }
        notifyListeners();
        return getCurrentFrame();
    }

    public synchronized GraphTraceFrame reset() {
        checkNotClosed();
        currentFrameIndex = 0;
        state = GraphReplayState.READY;
        notifyListeners();
        return getCurrentFrame();
    }

    public synchronized GraphTraceFrame jumpToFrame(int index) {
        checkNotClosed();
        if (index < 0 || index > lastFrameIndex) {
            throw new IndexOutOfBoundsException("Chỉ số frame không hợp lệ: " + index + " (0 đến " + lastFrameIndex + ").");
        }
        currentFrameIndex = index;
        if (index == lastFrameIndex) {
            state = GraphReplayState.FINISHED;
        } else if (index == 0) {
            state = GraphReplayState.READY;
        } else {
            state = GraphReplayState.PAUSED;
        }
        notifyListeners();
        return getCurrentFrame();
    }

    /**
     * Advances by one frame if currently in PLAYING state.
     * Auto-stops when the last frame is reached by transitioning to FINISHED.
     * Does not advance if PAUSED, READY, or FINISHED.
     * This method is driven by external clock (such as JavaFX Timeline or test driver).
     */
    public synchronized boolean tick() {
        if (closed || state != GraphReplayState.PLAYING) {
            return false;
        }
        if (currentFrameIndex < lastFrameIndex) {
            currentFrameIndex++;
            if (currentFrameIndex == lastFrameIndex) {
                state = GraphReplayState.FINISHED;
            }
            notifyListeners();
            return true;
        } else {
            state = GraphReplayState.FINISHED;
            notifyListeners();
            return false;
        }
    }

    public synchronized void setSpeed(double speedMultiplier) {
        checkNotClosed();
        this.speed = GraphReplaySpeed.fromMultiplier(speedMultiplier);
        notifyListeners();
    }

    public synchronized void setSpeed(GraphReplaySpeed speed) {
        checkNotClosed();
        this.speed = Objects.requireNonNull(speed, "speed không được null.");
        notifyListeners();
    }

    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            state = GraphReplayState.CLOSED;
            listeners.clear();
        }
    }

    public synchronized GraphReplayState getState() {
        return state;
    }

    public synchronized int getCurrentFrameIndex() {
        return currentFrameIndex;
    }

    public synchronized GraphTraceFrame getCurrentFrame() {
        return trace.getFrame(currentFrameIndex);
    }

    public int getFrameCount() {
        return trace.getFrameCount();
    }

    public GraphTrace getTrace() {
        return trace;
    }

    public synchronized double getSpeedMultiplier() {
        return speed.getMultiplier();
    }

    public synchronized GraphReplaySpeed getSpeed() {
        return speed;
    }

    public synchronized boolean canStepNext() {
        return !closed && state != GraphReplayState.CLOSED && currentFrameIndex < lastFrameIndex;
    }

    public synchronized boolean canStepPrevious() {
        return !closed && state != GraphReplayState.CLOSED && currentFrameIndex > 0;
    }

    public synchronized boolean canPlay() {
        return !closed && state != GraphReplayState.CLOSED && state != GraphReplayState.PLAYING && currentFrameIndex < lastFrameIndex;
    }

    public synchronized boolean canPause() {
        return !closed && state == GraphReplayState.PLAYING;
    }

    public synchronized boolean canReset() {
        return !closed && state != GraphReplayState.CLOSED && (currentFrameIndex > 0 || state != GraphReplayState.READY);
    }

    public synchronized boolean isFinished() {
        return state == GraphReplayState.FINISHED;
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    public void addChangeListener(Consumer<GraphReplaySession> listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeChangeListener(Consumer<GraphReplaySession> listener) {
        listeners.remove(listener);
    }

    private void notifyListeners() {
        for (Consumer<GraphReplaySession> listener : listeners) {
            try {
                listener.accept(this);
            } catch (Exception ignored) {
            }
        }
    }
}
