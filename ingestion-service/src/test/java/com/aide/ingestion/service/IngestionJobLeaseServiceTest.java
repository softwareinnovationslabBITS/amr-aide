package com.aide.ingestion.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IngestionJobLeaseServiceTest {
    private static final String JOB_ID = "8b93de48-6afb-4b82-bdbe-03743f1c2b68";

    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private IngestionJobLeaseService leaseService;

    @Test
    void allowsOnlyTheWorkerThatAcquiredTheDatabaseLease() {
        when(jdbcTemplate.update(anyString(), any(), any(), any())).thenReturn(1, 0);

        assertTrue(leaseService.claim(JOB_ID, "worker-a"));
        assertFalse(leaseService.claim(JOB_ID, "worker-b"));
        assertDoesNotThrow(() -> leaseService.assertLocallyOwned(JOB_ID));
    }

    @Test
    void stopsWorkerWhenDatabaseNoLongerConfirmsItsLease() {
        when(jdbcTemplate.update(anyString(), any(), any(), any())).thenReturn(1);
        assertTrue(leaseService.claim(JOB_ID, "worker-a"));
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class), eq(JOB_ID), eq("worker-a")))
                .thenReturn(false);

        assertThrows(IngestionJobLeaseService.LeaseLostException.class, () -> leaseService.assertOwned(JOB_ID));
        assertThrows(IngestionJobLeaseService.LeaseLostException.class, () -> leaseService.assertLocallyOwned(JOB_ID));
    }
}
