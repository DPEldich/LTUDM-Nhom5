package com.algorithmstudio.service;

/**
 * Scoped checkpoint probe interface for observing and testing mid-flight thread interruption
 * and deadlines inside core algorithm execution loops after computation has begun.
 */
@FunctionalInterface
public interface CoreCheckpointProbe {
    void onCheckpoint(String stage) throws InterruptedException;
}
