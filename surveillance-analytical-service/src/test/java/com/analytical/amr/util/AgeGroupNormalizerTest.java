package com.analytical.amr.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AgeGroupNormalizerTest {
    @Test
    void normalizesSourcePointsRangesAndAliases() {
        assertEquals("19 to 64 Years", AgeGroupNormalizer.normalize("45"));
        assertEquals("65 to 84 Years", AgeGroupNormalizer.normalize("65-74 years"));
        assertEquals("85+ Years", AgeGroupNormalizer.normalize("85 and Over"));
        assertEquals("Unknown", AgeGroupNormalizer.normalize("not reported"));
    }
}
