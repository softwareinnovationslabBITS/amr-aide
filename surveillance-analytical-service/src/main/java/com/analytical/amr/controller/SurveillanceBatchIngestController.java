package com.analytical.amr.controller;

import com.analytical.amr.dto.ingest.BatchIngestResult;
import com.analytical.amr.dto.ingest.CanonicalSurveillanceRecordDto;
import com.analytical.amr.service.AmrAnalyticsRefreshService;
import com.analytical.amr.service.SurveillanceBatchIngestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Applies Surveillance dataset lifecycle controls and refreshes analytical summaries. */
@RestController
@RequestMapping("/api/surveillance")
@RequiredArgsConstructor
@Slf4j
public class SurveillanceBatchIngestController {

    private final SurveillanceBatchIngestService batchIngestService;
    private final AmrAnalyticsRefreshService refreshService;
    private final com.analytical.amr.service.IsolateService isolateService;

    private final com.analytical.amr.service.DatasetLifecycleService lifecycle;

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/datasets/{jobId}/activation")
    public ResponseEntity<Map<String, Object>> setDatasetActive(@PathVariable java.util.UUID jobId, @RequestParam boolean active) {
        int changed = lifecycle.setActive(jobId, active);
        refreshService.clearRedisAndRefreshViews("dataset-availability-" + jobId);
        return ResponseEntity.ok(Map.of("jobId", jobId.toString(), "active", active, "updatedRows", changed));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/datasets/{jobId}/deletion")
    public ResponseEntity<Map<String, Object>> deleteDataset(
            @PathVariable java.util.UUID jobId,
            @RequestHeader(value = "X-User-ID", required = false) String requestedBy) {
        String actor = requestedBy == null || requestedBy.isBlank() ? "ingestion-service" : requestedBy;
        int deletedRows = lifecycle.delete(jobId, actor);
        refreshService.clearRedisAndRefreshViews("dataset-deletion-" + jobId);
        return ResponseEntity.ok(Map.of("jobId", jobId.toString(), "deleted", true,
                "deletedRows", deletedRows, "active", false));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/refresh")
    public ResponseEntity<Map<String, String>> refreshAnalytics() {
        log.info("Triggering surveillance analytics materialized view refresh");
        try {
            refreshService.clearRedisAndRefreshViews("Batch Ingestion Refresh");
            return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Surveillance materialized views refreshed"));
        } catch (Exception ex) {
            log.error("Failed to refresh surveillance views", ex);
            return ResponseEntity.internalServerError().body(Map.of("status", "ERROR", "message", ex.getMessage()));
        }
    }
}
