package com.analytical.amr.service;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

/** Serialize availability changes and deletion with queued writes for this dataset. */
@Service
@RequiredArgsConstructor
public class DatasetLifecycleService {
    private final JdbcTemplate jdbc;
    private final DatasetDeletionGuard guard;
    private final IsolateService isolates;
    @Transactional public int setActive(UUID job,boolean active) {
        lock(job);
        if(active)guard.requireAvailable(job);
        return isolates.setActiveBySourceUploadId(job,active,"ingestion-service");
    }
    @Transactional public int delete(UUID job,String actor) {
        lock(job);
        guard.markDeleted(job);
        return isolates.softDeleteBySourceUploadId(job,actor);
    }
    private void lock(UUID job) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",rs->{ },job.toString());
    }
}
