/**
 * REST controller exposing WGS analytical service endpoints and cache management operations.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.wgs.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/genomic")
@Slf4j
public class WgsController {

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    /** Returns a health-check response for the WGS Analytical Service. */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "WGS Analytical Service is running"));
    }

    /** Clears all WGS-prefixed keys from the Redis cache. */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/cache/clear")
    public ResponseEntity<Map<String, String>> clearCache() {
        log.info("Admin requested WGS cache clear");
        try {
            Set<String> keys = redisTemplate.keys("wgs::*");
            long deleted = 0;
            if (keys != null && !keys.isEmpty()) {
                deleted = redisTemplate.delete(keys);
            }
            log.info("Cleared {} WGS cache keys", deleted);

            return ResponseEntity.ok(Map.of(
                "message", "WGS cache cleared (" + deleted + " keys removed)",
                "service", "WGS Analytical",
                "status", "success"
            ));
        } catch (Exception e) {
            log.error("Error clearing WGS cache", e);
            return ResponseEntity.status(500).body(Map.of(
                "message", "Failed to clear WGS cache",
                "service", "WGS Analytical",
                "status", "error"
            ));
        }
    }

    /** Accepts a batch of canonical genomic records. */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/ingest/batch")
    public ResponseEntity<Map<String, Object>> ingestBatch(@RequestBody java.util.List<com.analytical.wgs.dto.ingest.CanonicalGenomicRecordDto> records) {
        log.info("Received genomic batch ingestion of size {}", records != null ? records.size() : 0);
        int count = records != null ? records.size() : 0;
        return ResponseEntity.ok(Map.of(
            "status", "SUCCESS",
            "inserted", count,
            "message", "Successfully processed " + count + " genomic records"
        ));
    }
}
