package com.analytical.ehr.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BoundedLookupCacheTest {

    @Test
    void createRejectsNonPositiveSize() {
        assertThrows(IllegalArgumentException.class, () -> BoundedLookupCache.create(0));
    }

    @Test
    void cacheEvictsOldestEntryWhenCapacityExceeded() {
        Map<String, Integer> cache = BoundedLookupCache.create(2);
        cache.put("a", 1);
        cache.put("b", 2);
        cache.put("c", 3);

        assertEquals(2, cache.size());
        assertFalse(cache.containsKey("a"));
    }
}
