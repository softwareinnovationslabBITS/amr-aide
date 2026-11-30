package com.analytical.amr.controller;

import com.analytical.amr.service.AmrAnalyticsRefreshService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AmrControllerTest {

    @Mock
    private AmrAnalyticsRefreshService amrAnalyticsRefreshService;

    @InjectMocks
    private AmrController controller;

    @Test
    void healthReturnsServiceStatus() {
        ResponseEntity<Map<String, String>> response = controller.health();

        assertEquals(200, response.getStatusCode().value());
        assertEquals("AMR Analytical Service is running", response.getBody().get("status"));
    }

    @Test
    void clearCacheReturnsAcceptedWhenMaintenanceStarts() {
        when(amrAnalyticsRefreshService.startAsyncClearRedisAndRefreshViews("admin-cache-maintenance"))
                .thenReturn("op-1");
        when(amrAnalyticsRefreshService.getLastClearedAt()).thenReturn("2026-04-25 10:15");

        ResponseEntity<Map<String, String>> response = controller.clearCache();

        assertEquals(202, response.getStatusCode().value());
        assertEquals("started", response.getBody().get("status"));
        assertEquals("op-1", response.getBody().get("operationId"));
    }

    @Test
    void streamOperationReturnsNotFoundWhenOperationUnknown() {
        when(amrAnalyticsRefreshService.openOperationStream("missing")).thenReturn(Optional.empty());

        ResponseEntity<SseEmitter> response = controller.streamCacheOperation("missing");

        assertEquals(404, response.getStatusCode().value());
    }
}
