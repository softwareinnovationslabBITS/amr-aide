package com.aide.ingestion.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Coordinates job execution across ingestion service replicas using durable database leases. */
@Service
@RequiredArgsConstructor
@Slf4j
public class IngestionJobLeaseService {
    private final JdbcTemplate jdbcTemplate;
    private final ConcurrentMap<String, String> localOwners = new ConcurrentHashMap<>();

    @Value("${ingestion.worker.lease-seconds:60}")
    private int leaseSeconds = 60;

    public boolean claim(String jobId, String workerId) {
        int claimed = jdbcTemplate.update("""
                UPDATE data_upload_jobs
                SET worker_lease_owner = ?,
                    worker_lease_until = CURRENT_TIMESTAMP + (? * INTERVAL '1 second')
                WHERE id = ?::uuid
                  AND status IN ('Queued', 'Unzipping', 'Running', 'Paused')
                  AND (worker_lease_owner IS NULL OR worker_lease_until IS NULL
                       OR worker_lease_until <= CURRENT_TIMESTAMP)
                """, workerId, leaseSeconds, jobId);
        if (claimed == 1) {
            localOwners.put(jobId, workerId);
            log.info("Claimed ingestion job lease job={} worker={} leaseSeconds={}", jobId, workerId, leaseSeconds);
            return true;
        }
        return false;
    }

    public void assertLocallyOwned(String jobId) {
        if (!localOwners.containsKey(jobId)) throw new LeaseLostException(jobId);
    }

    public void assertOwned(String jobId) {
        String workerId = localOwners.get(jobId);
        if (workerId == null) throw new LeaseLostException(jobId);
        Boolean owned = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM data_upload_jobs
                    WHERE id = ?::uuid AND worker_lease_owner = ?
                      AND worker_lease_until > CURRENT_TIMESTAMP
                )
                """, Boolean.class, jobId, workerId);
        if (!Boolean.TRUE.equals(owned)) {
            localOwners.remove(jobId, workerId);
            throw new LeaseLostException(jobId);
        }
    }

    public void release(String jobId, String workerId) {
        localOwners.remove(jobId, workerId);
        try {
            jdbcTemplate.update("""
                    UPDATE data_upload_jobs
                    SET worker_lease_owner = NULL, worker_lease_until = NULL
                    WHERE id = ?::uuid AND worker_lease_owner = ?
                    """, jobId, workerId);
        } catch (DataAccessException exception) {
            log.warn("Could not release ingestion job lease job={} worker={}: {}",
                    jobId, workerId, exception.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "${ingestion.worker.heartbeat-ms:15000}")
    public void renewActiveLeases() {
        localOwners.forEach((jobId, workerId) -> {
            try {
                int renewed = jdbcTemplate.update("""
                        UPDATE data_upload_jobs
                        SET worker_lease_until = CURRENT_TIMESTAMP + (? * INTERVAL '1 second')
                        WHERE id = ?::uuid AND worker_lease_owner = ?
                          AND worker_lease_until > CURRENT_TIMESTAMP
                        """, leaseSeconds, jobId, workerId);
                if (renewed != 1) {
                    localOwners.remove(jobId, workerId);
                    log.error("Ingestion job lease expired or changed owner job={} worker={}", jobId, workerId);
                }
            } catch (DataAccessException exception) {
                log.warn("Ingestion job lease heartbeat failed job={} worker={}: {}",
                        jobId, workerId, exception.getMessage());
            }
        });
    }

    public static final class LeaseLostException extends RuntimeException {
        public LeaseLostException(String jobId) {
            super("Ingestion worker no longer owns job " + UUID.fromString(jobId));
        }
    }
}
