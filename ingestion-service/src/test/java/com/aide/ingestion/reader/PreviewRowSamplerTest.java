package com.aide.ingestion.reader;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PreviewRowSamplerTest {
    private List<Integer> sample(int count) {
        PreviewRowSampler<Integer> sampler = new PreviewRowSampler<>(20);
        for (int row = 0; row < count; row++) {
            int slot = sampler.nextSlot();
            if (slot >= 0) sampler.put(slot, row);
        }
        return sampler.rows();
    }

    @Test void retainsSmallInputs() {
        assertEquals(List.of(0, 1, 2), sample(3));
    }

    @Test void samplesBeyondLeadingRowsWithBoundedSize() {
        List<Integer> rows = sample(2000);
        assertEquals(20, rows.size());
        assertEquals(20, rows.stream().distinct().count());
        assertTrue(rows.stream().anyMatch(row -> row >= 1000));
        assertTrue(rows.stream().anyMatch(row -> row < 1000));
    }

    @Test void samplingIsReproducible() {
        assertEquals(sample(2000), sample(2000));
    }
}
