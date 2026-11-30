package com.aide.ingestion.service;

import com.aide.ingestion.messaging.ConfirmedBatchPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Counts a queued batch only after the analytical transaction reports its durable outcome. */
@Service
@RequiredArgsConstructor
public class QueuedBatchDeliveryService {
    private final BatchDeliveryLedgerService ledger;
    private final ConfirmedBatchPublisher publisher;
    private final IngestionJobLeaseService leases;
    private final JobProgressService progress;

    @Value("${ingestion.delivery.completion-timeout-seconds:600}")
    private int completionTimeout;

    public Confirmation deliver(List<Map<String, Object>> batch, String jobId, String domain) {
        leases.assertOwned(jobId);
        var delivery = ledger.start(jobId, batch);
        if (delivery.isCommitted()) return new Confirmation(delivery, false);
        if ("FAILED".equals(delivery.state())) throw new IllegalStateException("Batch was previously rejected: " + delivery.batchId());
        List<Map<String, Object>> payload = batch.stream().map(row -> {
            Map<String, Object> copy = new LinkedHashMap<>(row);
            copy.remove("__ingestion_source_ordinal");
            return copy;
        }).toList();
        try {
            publisher.publish(domain, jobId, delivery.batchId(), payload);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(completionTimeout);
            while (System.nanoTime() < deadline) {
                leases.assertOwned(jobId);
                var receipt = ledger.load(jobId, delivery.batchId());
                if (receipt.isCommitted()) return new Confirmation(receipt, true);
                if ("FAILED".equals(receipt.state())) throw new IllegalStateException("Analytical batch was rejected");
                if ("PAUSE".equalsIgnoreCase(progress.checkControl(jobId))) {
                    progress.markControlStatus(jobId, "PAUSED");
                    long pausedAt = System.nanoTime();
                    while ("PAUSE".equalsIgnoreCase(progress.checkControl(jobId))) {
                        leases.assertOwned(jobId);
                        Thread.sleep(250);
                    }
                    deadline += System.nanoTime() - pausedAt;
                    progress.markControlStatus(jobId, "RUNNING");
                }
                if ("CANCEL".equalsIgnoreCase(progress.checkControl(jobId))) {
                    throw new RuntimeException(new InterruptedException("Job cancelled while awaiting analytical outcome"));
                }
                Thread.sleep(250);
            }
            // A missing receipt is uncertain: the analytical transaction may still commit.
            throw new IllegalStateException("Analytical completion deadline exceeded; delivery remains pending");
        } catch (RuntimeException exception) {
            throw exception;
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new IllegalStateException("Queued batch outcome was not confirmed", exception);
        }
    }

    public record Confirmation(BatchDeliveryLedgerService.Delivery delivery, boolean newlyCommitted) { }
}
