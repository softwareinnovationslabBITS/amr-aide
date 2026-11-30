package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

class OllamaMappingClientTest {
    @Test
    void structuredCallsUseTheirConfiguredSamplingAndSchema() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        var request = org.mockito.ArgumentCaptor.forClass(HttpEntity.class);
        when(restTemplate.postForObject(
                        eq("http://ollama:11434/api/chat"), request.capture(), eq(Map.class)))
                .thenReturn(Map.of("message", Map.of("content", "{}")));
        var client =
                new OllamaMappingClient(
                        restTemplate, "http://ollama:11434", "local-model", 32768, 8192);
        org.springframework.test.util.ReflectionTestUtils.setField(client, "temperature", 0.2);
        org.springframework.test.util.ReflectionTestUtils.setField(
                client, "planningTemperature", 1.0);
        org.springframework.test.util.ReflectionTestUtils.setField(client, "planningThink", true);
        var schema = Map.<String, Object>of("type", "object");
        client.completeTask("clinical-layout", "system", "user", 4096, schema);
        var body = (Map<?, ?>) request.getValue().getBody();
        assertEquals(schema, body.get("format"));
        assertEquals(true, body.get("think"));
        assertEquals(1.0, ((Map<?, ?>) body.get("options")).get("temperature"));
        assertEquals(
                0.2,
                ((Map<?, ?>) client.createRequest("system", "user").get("options"))
                        .get("temperature"));
    }

    @Test
    void requestsDisableThinkingAndReserveConfiguredContextAndOutput() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.postForObject(
                        eq("http://ollama:11434/api/chat"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(
                        Map.of(
                                "model",
                                "gemma4:26b",
                                "message",
                                Map.of("content", "OK"),
                                "prompt_eval_count",
                                12,
                                "eval_count",
                                1));
        OllamaMappingClient client =
                new OllamaMappingClient(
                        restTemplate, "http://ollama:11434/", "gemma4:26b", 32768, 8192);

        String result = client.complete("system", "user");

        assertEquals("OK", result);
        var request = client.createRequest("system", "user");
        assertEquals(Boolean.FALSE, request.get("think"));
        assertEquals(32768, ((Map<?, ?>) request.get("options")).get("num_ctx"));
        assertEquals(8192, ((Map<?, ?>) request.get("options")).get("num_predict"));
        assertFalse(((java.util.List<?>) request.get("messages")).isEmpty());
    }
}
