package com.analytical.ehr.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.analytical.ehr.dto.DropdownResponse;
import com.analytical.ehr.util.MetadataProvider;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class MetadataControllerTest {

    @Test
    void getMetadataReturnsBadRequestForUnknownType() {
        MetadataController controller =
                new MetadataController(
                        new com.analytical.ehr.service.IngestionRecordMetadata(
                                new com.fasterxml.jackson.databind.ObjectMapper()),
                        Map.of(),
                        null);

        var response = controller.getMetadata("unknown");

        assertEquals(400, response.getStatusCode().value());
    }

    @Test
    void getMetadataReturnsProviderDataWhenFound() {
        MetadataProvider provider = () -> List.of(DropdownResponse.of("A", "A"));
        MetadataController controller =
                new MetadataController(
                        new com.analytical.ehr.service.IngestionRecordMetadata(
                                new com.fasterxml.jackson.databind.ObjectMapper()),
                        Map.of("organisms", provider),
                        null);

        var response = controller.getMetadata("organisms");

        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
        assertEquals("A", response.getBody().get(0).getValue());
    }

    @Test
    void getMetadataReturnsServerErrorWhenProviderThrows() {
        MetadataProvider provider =
                () -> {
                    throw new RuntimeException("boom");
                };
        MetadataController controller =
                new MetadataController(
                        new com.analytical.ehr.service.IngestionRecordMetadata(
                                new com.fasterxml.jackson.databind.ObjectMapper()),
                        Map.of("organisms", provider),
                        null);

        var response = controller.getMetadata("organisms");

        assertEquals(200, response.getStatusCode().value());
        assertEquals(0, response.getBody().size());
    }
}
