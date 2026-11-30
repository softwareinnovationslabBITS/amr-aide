/**
 * REST controller exposing AMR analytical service endpoints and cache management operations.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.amr.controller;

import com.analytical.amr.service.AmrAnalyticsRefreshService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/api/surveillance")
@Slf4j
public class AmrController {

    @Autowired
    private AmrAnalyticsRefreshService amrAnalyticsRefreshService;

    /** Returns the health status of the AMR Analytical Service. */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "AMR Analytical Service is running"));
    }

    /**
     * Single admin cache maintenance endpoint.
     *
     * Clears AMR Redis keys and refreshes AMR analytical materialized views.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/cache/clear")
    public ResponseEntity<Map<String, String>> clearCache() {
        log.info("Admin requested AMR Cache (clear + refresh)");
        try {
            String operationId = amrAnalyticsRefreshService.startAsyncClearRedisAndRefreshViews("admin-cache-maintenance");
            return ResponseEntity.accepted().body(Map.of(
                "message", "AMR Cache started. This may take a while for large datasets.",
                "service", "AMR Analytical",
                "status", "started",
                "operationId", operationId,
                "lastClearedAt", amrAnalyticsRefreshService.getLastClearedAt()
            ));
        } catch (Exception e) {
            log.error("Error during AMR Cache", e);
            return ResponseEntity.status(500).body(Map.of(
                "message", "Failed to start AMR cache maintenance",
                "service", "AMR Analytical",
                "status", "error"
            ));
        }
    }

    /** Returns the latest successful AMR cache clear time at minute granularity. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/cache/last-cleared")
    public ResponseEntity<Map<String, String>> getLastClearedAt() {
        return ResponseEntity.ok(Map.of(
                "service", "AMR Analytical",
                "lastClearedAt", amrAnalyticsRefreshService.getLastClearedAt()));
    }

    /** Streams the status of an async AMR Cache operation. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(value = "/cache/operations/{operationId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> streamCacheOperation(@PathVariable String operationId) {
        return amrAnalyticsRefreshService.openOperationStream(operationId)
                .map(emitter -> ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM).body(emitter))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
