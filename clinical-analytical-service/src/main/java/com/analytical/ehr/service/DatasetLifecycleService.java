package com.analytical.ehr.service;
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
    private final com.analytical.ehr.repository.FactAmrRepository facts;
    @Transactional public int setActive(UUID job,boolean active) {
        lock(job);
        if(active)guard.requireAvailable(job);
        return facts.setActiveByJobId(job.toString(),active);
    }
    @Transactional public int delete(UUID job,String actor) {
        lock(job);
        guard.markDeleted(job);
        return facts.setActiveByJobId(job.toString(),false);
    }
    private void lock(UUID job) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",rs->{ },job.toString());
    }
}
