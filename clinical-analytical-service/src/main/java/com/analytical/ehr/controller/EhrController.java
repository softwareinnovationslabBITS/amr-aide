/**
 * REST controller exposing EHR analytical service endpoints and cache management operations.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.ehr.controller;

import com.analytical.ehr.service.EhrAnalyticsRefreshService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/api/clinical")
@Slf4j
public class EhrController {

    @Autowired
    private EhrAnalyticsRefreshService ehrAnalyticsRefreshService;

    /** Returns a health-check response for the EHR Analytical Service. */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "EHR Analytical Service is running"));
    }

    /** Starts an async EHR cache clear and materialized-view refresh operation. */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/cache/clear")
    public ResponseEntity<Map<String, String>> clearCache() {
        log.info("Admin requested EHR cache maintenance (clear + refresh)");
        try {
            String operationId = ehrAnalyticsRefreshService
                    .startAsyncClearRedisAndRefreshViews("admin-cache-maintenance");
            return ResponseEntity.accepted().body(Map.of(
                "message", "EHR cache maintenance started. This may take a while for large datasets.",
                "service", "EHR Analytical",
                "status", "started",
                "operationId", operationId,
                "lastClearedAt", ehrAnalyticsRefreshService.getLastClearedAt()
            ));
        } catch (Exception e) {
            log.error("Error starting EHR cache maintenance", e);
            return ResponseEntity.status(500).body(Map.of(
                "message", "Failed to start EHR cache maintenance",
                "service", "EHR Analytical",
                "status", "error"
            ));
        }
    }

    /** Returns the latest successful EHR cache clear time at minute granularity. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/cache/last-cleared")
    public ResponseEntity<Map<String, String>> getLastClearedAt() {
        return ResponseEntity.ok(Map.of(
                "service", "EHR Analytical",
                "lastClearedAt", ehrAnalyticsRefreshService.getLastClearedAt()));
    }

    /** Streams operation status for an async EHR cache maintenance run. */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(value = "/cache/operations/{operationId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> streamCacheOperation(@PathVariable String operationId) {
        return ehrAnalyticsRefreshService.openOperationStream(operationId)
                .map(emitter -> ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM).body(emitter))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
