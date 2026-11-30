package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

class TargetDbCatalogServiceTest {
    private RestTemplate rest;
    private TargetDbCatalogService catalog;

    @BeforeEach
    void setUp() {
        rest = mock(RestTemplate.class);
        catalog = new TargetDbCatalogService(rest);
        ReflectionTestUtils.setField(catalog, "clinicalMetadataUrl", "http://clinical/schema");
        ReflectionTestUtils.setField(catalog, "clinicalValuesUrl", "http://clinical/values");
    }

    @Test
    void missingMetadataStopsPreparationInsteadOfInventingSchema() {
        when(rest.exchange(
                        eq("http://clinical/schema"),
                        eq(HttpMethod.GET),
                        any(HttpEntity.class),
                        eq(String.class)))
                .thenThrow(new IllegalStateException("offline"));
        assertThrows(
                IllegalStateException.class,
                () -> catalog.getFormattedTargetSchemaPrompt("CLINICAL"));
        assertThrows(IllegalStateException.class, () -> catalog.getTargetTableNames("CLINICAL"));
    }

    @Test
    void tableNamesComeFromLiveSchema() {
        when(rest.exchange(
                        eq("http://clinical/schema"),
                        eq(HttpMethod.GET),
                        any(HttpEntity.class),
                        eq(String.class)))
                .thenReturn(
                        ResponseEntity.ok(
                                "{\"tables\":[{\"name\":\"fact_amr\"},{\"name\":\"dim_patient\"}]}"));
        assertEquals(
                java.util.List.of("fact_amr", "dim_patient"),
                catalog.getTargetTableNames("CLINICAL"));
        assertEquals(
                java.util.List.of("fact_amr", "dim_patient"),
                catalog.getTargetTableNames("CLINICAL"));
        verify(rest, times(1))
                .exchange(
                        eq("http://clinical/schema"),
                        eq(HttpMethod.GET),
                        any(HttpEntity.class),
                        eq(String.class));
    }

    @Test
    void unsupportedDomainIsRejectedBeforeDiscovery() {
        assertThrows(IllegalArgumentException.class, () -> catalog.getTargetTableNames("GENOMIC"));
        verifyNoInteractions(rest);
    }

    @Test
    void mappingPromptUsesCanonicalApiFieldsWithoutPhysicalStorageNames() {
        when(rest.exchange(
                        eq("http://clinical/schema"),
                        eq(HttpMethod.GET),
                        any(HttpEntity.class),
                        eq(String.class)))
                .thenReturn(
                        ResponseEntity.ok(
                                """
                        {"tables":[{"name":"physical_fact","columns":[{"name":"result_observed_at"}]}],
                         "ingestionRecord":{"patientId":"String","resultObservedAt":"OffsetDateTime"}}
                        """));
        when(rest.exchange(
                        eq("http://clinical/values"),
                        eq(HttpMethod.GET),
                        any(HttpEntity.class),
                        eq(String.class)))
                .thenReturn(ResponseEntity.ok("{}"));
        String prompt = catalog.getFormattedTargetSchemaPrompt("CLINICAL");
        assertTrue(prompt.contains("resultObservedAt"));
        assertFalse(prompt.contains("result_observed_at"));
        assertFalse(prompt.contains("physical_fact"));
    }
}
