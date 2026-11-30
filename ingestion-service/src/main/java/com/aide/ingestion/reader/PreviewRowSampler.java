package com.aide.ingestion.reader;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class PreviewRowSampler<T> {
    private final int capacity;
    private final Random random = new Random(0);
    private final List<T> rows = new ArrayList<>();
    private long seen;

    public PreviewRowSampler(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("Preview size must be positive");
        this.capacity = capacity;
    }

    public int nextSlot() {
        seen++;
        if (seen <= capacity) return (int) seen - 1;
        long selected = random.nextLong(seen);
        return selected < capacity ? (int) selected : -1;
    }

    public void put(int slot, T row) {
        if (slot == rows.size()) rows.add(row);
        else rows.set(slot, row);
    }

    public List<T> rows() {
        return new ArrayList<>(rows);
    }
}
