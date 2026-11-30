package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aide.ingestion.dto.IngestionSampleResponse;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PreviewFeedbackServiceTest {
    @Test
    void returnsAdvisoryWithoutChangingValidationState() {
        var client = mock(OllamaMappingClient.class);
        when(client.completeTask(
                        eq("preview-feedback"), anyString(), anyString(), eq(1024), anyMap()))
                .thenReturn("{\"message\":\"Check the selected join keys.\"}");
        var service = new PreviewFeedbackService(client, new ObjectMapper());
        ReflectionTestUtils.setField(service, "outputTokens", 1024);
        var response =
                IngestionSampleResponse.builder()
                        .domain("SURVEILLANCE")
                        .needsUserGuidance(true)
                        .explanation("Reviewer explicitly declared collection year 2026")
                        .build();
        service.review(response);
        assertEquals("Check the selected join keys.", response.getPreviewFeedback());
        assertTrue(response.isNeedsUserGuidance());
        assertNull(response.getMappingApprovalId());
        verify(client)
                .completeTask(
                        eq("preview-feedback"),
                        anyString(),
                        contains("Reviewer explicitly declared collection year 2026"),
                        eq(1024),
                        anyMap());
    }

    @Test
    void unavailableReviewDoesNotClaimSuccess() {
        var client = mock(OllamaMappingClient.class);
        when(client.completeTask(
                        eq("preview-feedback"), anyString(), anyString(), anyInt(), anyMap()))
                .thenThrow(new IllegalStateException("Unavailable"));
        var response = IngestionSampleResponse.builder().domain("SURVEILLANCE").build();
        new PreviewFeedbackService(client, new ObjectMapper()).review(response);
        assertTrue(response.getPreviewFeedback().contains("unavailable"));
        assertFalse(response.getPreviewFeedback().contains("verified"));
    }
}
