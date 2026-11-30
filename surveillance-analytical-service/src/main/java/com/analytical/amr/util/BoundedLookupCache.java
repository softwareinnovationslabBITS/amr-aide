package com.analytical.amr.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Creates access-ordered lookup caches with a fixed maximum size.
 */
public final class BoundedLookupCache {

    private BoundedLookupCache() {
    }

    public static <K, V> Map<K, V> create(int maxEntries) {
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be positive");
        }
        return new LinkedHashMap<>(Math.max(16, maxEntries), 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > maxEntries;
            }
        };
    }
}
