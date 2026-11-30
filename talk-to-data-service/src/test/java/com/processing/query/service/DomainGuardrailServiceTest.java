package com.processing.query.service;

import com.processing.query.dto.LlmGuardrailResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DomainGuardrailServiceTest {
    @Test
    void rejectsProhibitedCategoryEvenWhenModelContradictsItsAllowedFlag() {
        var client = mock(LlmClient.class);
        when(client.evaluateGuardrail(any())).thenReturn(LlmGuardrailResponse.builder()
                .allowed(true).category("DATABASE_OPERATION").build());
        assertFalse(new DomainGuardrailService(client).evaluate("Clear stored results").isAllowed());
    }

    @Test
    void acceptsOnlyExplicitAllowedCategory() {
        var client = mock(LlmClient.class);
        when(client.evaluateGuardrail(any())).thenReturn(LlmGuardrailResponse.builder()
                .allowed(true).category("ALLOWED_SURVEILLANCE_OR_KNOWLEDGE").build());
        assertTrue(new DomainGuardrailService(client).evaluate("Count observations").isAllowed());
        when(client.evaluateGuardrail(any())).thenReturn(LlmGuardrailResponse.builder().allowed(true).build());
        assertFalse(new DomainGuardrailService(client).evaluate("Count observations").isAllowed());
    }
}
