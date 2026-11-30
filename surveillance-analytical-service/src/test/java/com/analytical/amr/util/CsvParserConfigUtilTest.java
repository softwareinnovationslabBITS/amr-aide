package com.analytical.amr.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvParserConfigUtilTest {

    @Test
    void getIntParsesValidIntegerAndReturnsNullForInvalid() {
        Map<String, Object> config = Map.of("rows", "12", "bad", "abc");

        assertEquals(12, CsvParserConfigUtil.getInt(config, "rows"));
        assertNull(CsvParserConfigUtil.getInt(config, "missing"));
        assertNull(CsvParserConfigUtil.getInt(config, "bad"));
    }

    @Test
    void getBooleanHandlesCommonRepresentations() {
        Map<String, Object> config = Map.of(
                "a", "true",
                "b", "1",
                "c", "no",
                "d", ""
        );

        assertTrue(CsvParserConfigUtil.getBoolean(config, "a", false));
        assertTrue(CsvParserConfigUtil.getBoolean(config, "b", false));
        assertFalse(CsvParserConfigUtil.getBoolean(config, "c", true));
        assertTrue(CsvParserConfigUtil.getBoolean(config, "d", true));
    }

    @Test
    void resolveMappedFieldIndexesResolvesOnlyKnownHeaders() {
        Map<String, Object> parserConfig = Map.of(
                AmrIngestionConstants.ParserConfigKeys.FIELD_MAPPINGS,
                Map.of("pathogen", "Pathogen", "drug", "Drug", "ignored", "Unknown")
        );
        Map<String, Integer> headers = Map.of("pathogen", 0, "drug", 3);

        Map<String, Integer> mapped = CsvParserConfigUtil.resolveMappedFieldIndexes(parserConfig, headers);

        assertEquals(2, mapped.size());
        assertEquals(0, mapped.get("pathogen"));
        assertEquals(3, mapped.get("drug"));
    }
}
