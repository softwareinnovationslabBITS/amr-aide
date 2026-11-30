package com.analytical.ehr.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

/** A committed tombstone prevents late queued batches from recreating deleted datasets. */
@Service
@RequiredArgsConstructor
public class DatasetDeletionGuard {
    private final JdbcTemplate jdbc;
    @Transactional public void markDeleted(UUID job) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",rs->{ },job.toString());
        jdbc.update("INSERT INTO ingestion_internal.dataset_tombstone(job_id) VALUES (?) ON CONFLICT DO NOTHING",job);
    }
    public void requireAvailable(UUID job) {
        if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM ingestion_internal.dataset_tombstone WHERE job_id=?)",Boolean.class,job)))
            throw new IllegalArgumentException("Deleted dataset cannot be activated");
    }
}
