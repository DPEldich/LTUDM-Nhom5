package com.algorithmstudio.protocol.codec;

/**
 * Strict JSON null literal node.
 */
public final class StrictNull extends StrictElement {

    public static final StrictNull INSTANCE = new StrictNull();

    private StrictNull() {}

    @Override
    public String toString() {
        return "null";
    }
}
