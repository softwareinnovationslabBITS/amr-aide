package com.aide.ingestion.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileProfileDtoTest {
    @Test
    void serializesZipProfileWithItsPublicJsonFieldNames() {
        var profile = FileProfileDto.builder()
                .isMultiFileZip(true)
                .previewRowsCount(50)
                .totalRows(0)
                .build();

        var json = new ObjectMapper().valueToTree(profile);

        assertTrue(json.path("multiFileZip").asBoolean());
        assertEquals(50, json.path("previewRowsCount").asInt());
        assertEquals(0, json.path("totalRows").asLong());
    }
}
