package com.algorithmstudio.protocol.codec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * Strict JSON array node.
 */
public final class StrictArray extends StrictElement implements Iterable<StrictElement> {

    private final List<StrictElement> elements = new ArrayList<>();

    public void add(StrictElement element) {
        elements.add(element != null ? element : StrictNull.INSTANCE);
    }

    public int size() {
        return elements.size();
    }

    public boolean isEmpty() {
        return elements.isEmpty();
    }

    public StrictElement get(int index) {
        return elements.get(index);
    }

    public List<StrictElement> getElements() {
        return Collections.unmodifiableList(elements);
    }

    @Override
    public Iterator<StrictElement> iterator() {
        return elements.iterator();
    }

    @Override
    public String toString() {
        return elements.toString();
    }
}
