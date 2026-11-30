package com.aide.ingestion.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** Bounded-cardinality ingestion metrics exported through the service Prometheus endpoint. */
@Component
@RequiredArgsConstructor
public class IngestionMetricsService {
    private final MeterRegistry registry;
    private final JdbcTemplate jdbcTemplate;

    @PostConstruct
    void registerDeliveryGauges() {
        Gauge.builder("ingestion.delivery.pending", this, service -> service.pendingDeliveries(jdbcTemplate))
                .description("Number of downstream batches awaiting commit confirmation")
                .register(registry);
        Gauge.builder("ingestion.delivery.oldest.pending.seconds", this, service -> service.oldestPendingSeconds(jdbcTemplate))
                .description("Age in seconds of the oldest downstream batch awaiting commit")
                .register(registry);
    }

    public void recordBatch(String domain, int published, int inserted, int duplicates, int rejected, int deliveryFailed) {
        increment("ingestion.batch.rows", domain, "published", published);
        increment("ingestion.batch.rows", domain, "inserted", inserted);
        increment("ingestion.batch.rows", domain, "duplicate", duplicates);
        increment("ingestion.batch.rows", domain, "rejected", rejected);
        increment("ingestion.batch.rows", domain, "delivery_failed", deliveryFailed);
    }

    public void recordJoin(String domain, String relation, String outcome) {
        Counter.builder("ingestion.join.lookup")
                .tag("domain", normalize(domain))
                .tag("relation", normalize(relation))
                .tag("outcome", normalize(outcome))
                .description("Clinical related-table join outcomes")
                .register(registry).increment();
    }

    public void recordLifecycle(String action, String outcome) {
        Counter.builder("ingestion.lifecycle.action")
                .tag("action", normalize(action))
                .tag("outcome", normalize(outcome))
                .description("Dataset lifecycle operations and acknowledgements")
                .register(registry).increment();
    }

    private void increment(String metric, String domain, String outcome, int count) {
        if (count <= 0) return;
        Counter.builder(metric).tag("domain", normalize(domain)).tag("outcome", outcome)
                .register(registry).increment(count);
    }

    private double pendingDeliveries(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ingestion_batch_delivery WHERE state='PENDING'", Double.class);
    }

    private double oldestPendingSeconds(JdbcTemplate jdbc) {
        Double age = jdbc.queryForObject("""
                SELECT COALESCE(EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - MIN(created_at))), 0)
                FROM ingestion_batch_delivery WHERE state='PENDING'
                """, Double.class);
        return age == null ? 0d : age;
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? "unknown" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
    }
}
