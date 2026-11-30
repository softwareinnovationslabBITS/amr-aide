package com.analytical.ehr.controller;

import com.analytical.ehr.dto.ingest.BatchIngestResult;
import com.analytical.ehr.dto.ingest.CanonicalClinicalRecordDto;
import com.analytical.ehr.service.ClinicalBatchIngestService;
import com.analytical.ehr.service.EhrAnalyticsRefreshService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Applies Clinical dataset lifecycle controls and refreshes analytical summaries. */
@RestController
@RequestMapping("/api/clinical")
@RequiredArgsConstructor
@Slf4j
public class ClinicalBatchIngestController {

    private final EhrAnalyticsRefreshService refreshService;


    private final com.analytical.ehr.service.DatasetLifecycleService lifecycle;

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/datasets/{jobId}/activation")
    public ResponseEntity<Map<String, Object>> setDatasetActive(@PathVariable String jobId, @RequestParam boolean active) {
        int changed = lifecycle.setActive(java.util.UUID.fromString(jobId), active);
        long cleared = refreshService.clearRedisAndRefreshViews("dataset-availability-" + jobId);
        return ResponseEntity.ok(Map.of("jobId", jobId, "active", active, "updatedRows", changed, "clearedCacheKeys", cleared));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/datasets/{jobId}/deletion")
    public ResponseEntity<Map<String, Object>> deleteDataset(@PathVariable String jobId) {
        int deletedRows = lifecycle.delete(java.util.UUID.fromString(jobId), "ingestion-service");
        long cleared = refreshService.clearRedisAndRefreshViews("dataset-deletion-" + jobId);
        return ResponseEntity.ok(Map.of("jobId", jobId, "deleted", true,
                "deletedRows", deletedRows, "active", false, "clearedCacheKeys", cleared));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/refresh")
    public ResponseEntity<Map<String, String>> refreshAnalytics() {
        log.info("Triggering clinical analytics materialized view refresh");
        try {
            long cleared = refreshService.clearRedisAndRefreshViews("clinical-batch-ingest");
            return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Clinical materialized views refreshed (" + cleared + " keys cleared)"));
        } catch (Exception ex) {
            log.error("Failed to refresh clinical views", ex);
            return ResponseEntity.internalServerError().body(Map.of("status", "ERROR", "message", ex.getMessage()));
        }
    }
}
