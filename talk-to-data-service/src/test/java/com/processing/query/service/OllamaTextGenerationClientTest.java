package com.processing.query.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class OllamaTextGenerationClientTest {
    private OllamaTextGenerationClient client;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        client = new OllamaTextGenerationClient(new RestTemplateBuilder(),
                "http://ollama:11434", "local-model", 32768, 10000, 180000);
        server = MockRestServiceServer.bindTo((RestTemplate)
                ReflectionTestUtils.getField(client, "restTemplate")).build();
    }

    @Test
    void reasoningRequestUsesConfiguredBudgetAndReturnsOnlyAnswer() {
        server.expect(requestTo("http://ollama:11434/api/chat"))
                .andExpect(jsonPath("$.think").value(true))
                .andExpect(jsonPath("$.options.num_predict").value(4096))
                .andRespond(withSuccess("{\"message\":{\"thinking\":\"private reasoning\","
                        + "\"content\":\"SELECT count(*) FROM fact_amr\"},\"done_reason\":\"stop\"}", MediaType.APPLICATION_JSON));
        assertEquals("SELECT count(*) FROM fact_amr", client.generate("Count records", 4096, "json", true));
        server.verify();
    }

    @Test
    void fastRequestsKeepReasoningDisabled() {
        server.expect(requestTo("http://ollama:11434/api/chat"))
                .andExpect(jsonPath("$.think").value(false))
                .andExpect(jsonPath("$.options.num_predict").value(512))
                .andRespond(withSuccess("{\"message\":{\"content\":\"allowed\"}}", MediaType.APPLICATION_JSON));
        assertEquals("allowed", client.generate("Check domain", 512, "json", false));
        server.verify();
    }

    @Test
    void exhaustedReasoningCannotBeMistakenForAnswer() {
        server.expect(requestTo("http://ollama:11434/api/chat"))
                .andRespond(withSuccess("{\"message\":{\"thinking\":\"unfinished\",\"content\":\"\"},"
                        + "\"done_reason\":\"length\"}", MediaType.APPLICATION_JSON));
        var error = assertThrows(IllegalStateException.class, () -> client.generate("Query", 4096, "json", true));
        assertTrue(error.getMessage().contains("doneReason=length"));
        server.verify();
    }

    @Test
    void oversizedRequestsAreRejectedBeforeInference() {
        assertThrows(IllegalArgumentException.class, () -> client.generate("a".repeat(120000), 4096, "json", true));
        server.verify();
    }
}
