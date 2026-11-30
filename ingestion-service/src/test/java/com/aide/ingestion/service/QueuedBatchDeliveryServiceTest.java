package com.aide.ingestion.service;

import com.aide.ingestion.messaging.ConfirmedBatchPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class QueuedBatchDeliveryServiceTest {
    private final BatchDeliveryLedgerService ledger = mock(BatchDeliveryLedgerService.class);
    private final ConfirmedBatchPublisher publisher = mock(ConfirmedBatchPublisher.class);
    private final IngestionJobLeaseService leases = mock(IngestionJobLeaseService.class);
    private final JobProgressService progress = mock(JobProgressService.class);
    private final QueuedBatchDeliveryService service = new QueuedBatchDeliveryService(ledger, publisher, leases, progress);
    private final List<Map<String, Object>> batch = List.of(Map.of("patientId", "person", "__ingestion_source_ordinal", 7));

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "completionTimeout", 1);
    }

    @Test
    void waitsForAnalyticalCommitRatherThanCountingBrokerAcceptance() throws Exception {
        when(ledger.start("job", batch)).thenReturn(receipt("PENDING"));
        when(ledger.load("job", "batch")).thenReturn(receipt("COMMITTED"));

        var result = service.deliver(batch, "job", "CLINICAL");

        assertTrue(result.newlyCommitted());
        assertEquals(1, result.delivery().inserted());
        verify(publisher).publish("CLINICAL", "job", "batch", List.of(Map.of("patientId", "person")));
        assertTrue(batch.get(0).containsKey("__ingestion_source_ordinal"));
    }

    @Test
    void doesNotRepublishAnAlreadyCommittedBatch() {
        when(ledger.start("job", batch)).thenReturn(receipt("COMMITTED"));
        assertFalse(service.deliver(batch, "job", "CLINICAL").newlyCommitted());
        verifyNoInteractions(publisher);
    }

    @Test
    void leavesUncertainDeliveryPendingAfterBrokerFailure() throws Exception {
        when(ledger.start("job", batch)).thenReturn(receipt("PENDING"));
        doThrow(new IllegalStateException("No broker confirmation")).when(publisher)
                .publish(anyString(), anyString(), anyString(), anyList());
        assertThrows(IllegalStateException.class, () -> service.deliver(batch, "job", "CLINICAL"));
        verify(ledger, never()).failed(anyString(), any(), anyString());
        verify(ledger, never()).committed(anyString(), any(), anyInt(), anyInt(), anyInt());
    }

    @Test
    void rejectsFailedAnalyticalOutcomeWithoutReportingInsertion() {
        when(ledger.start("job", batch)).thenReturn(receipt("PENDING"));
        when(ledger.load("job", "batch")).thenReturn(receipt("FAILED"));
        assertThrows(IllegalStateException.class, () -> service.deliver(batch, "job", "CLINICAL"));
    }

    @Test
    void doesNotMarkACompletionTimeoutAsAConfirmedFailure() {
        ReflectionTestUtils.setField(service, "completionTimeout", 0);
        when(ledger.start("job", batch)).thenReturn(receipt("PENDING"));
        assertThrows(IllegalStateException.class, () -> service.deliver(batch, "job", "CLINICAL"));
        verify(ledger, never()).failed(anyString(), any(), anyString());
    }

    private BatchDeliveryLedgerService.Delivery receipt(String state) {
        return new BatchDeliveryLedgerService.Delivery("batch", state, 1, "COMMITTED".equals(state) ? 1 : 0, 0, 0, 0);
    }
}
