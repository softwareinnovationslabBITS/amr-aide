package com.aide.ingestion.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Durable delivery receipt keyed by the content-stable identity of an output batch. */
@Service
@RequiredArgsConstructor
public class BatchDeliveryLedgerService {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @Transactional
    public Delivery start(String jobId, List<Map<String, Object>> rows) {
        String batchId = batchId(rows);
        jdbcTemplate.update("""
                INSERT INTO ingestion_batch_delivery(job_id, batch_id, published_rows, state, attempts, created_at, updated_at)
                VALUES (?, ?, ?, 'PENDING', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                ON CONFLICT (job_id, batch_id) DO UPDATE
                SET attempts = ingestion_batch_delivery.attempts + 1, updated_at = CURRENT_TIMESTAMP
                """, jobId, batchId, rows.size());
        return load(jobId, batchId);
    }

    public Delivery load(String jobId, String batchId) {
        return jdbcTemplate.queryForObject("""
                SELECT batch_id, state, published_rows, inserted_rows, duplicate_rows, rejected_rows, delivery_failed_rows
                FROM ingestion_batch_delivery WHERE job_id = ? AND batch_id = ?
                """, (rs, rowNum) -> new Delivery(rs.getString("batch_id"), rs.getString("state"),
                rs.getInt("published_rows"), rs.getInt("inserted_rows"), rs.getInt("duplicate_rows"),
                rs.getInt("rejected_rows"), rs.getInt("delivery_failed_rows")), jobId, batchId);
    }

    @Transactional
    public void committed(String jobId, Delivery delivery, int inserted, int duplicates, int rejected) {
        if (delivery.isCommitted()) {
            if (delivery.inserted()!=inserted || delivery.duplicates()!=duplicates || delivery.rejected()!=rejected)
                throw new IllegalArgumentException("Duplicate outcome conflicts with the original receipt");
            return;
        }
        int completed = jdbcTemplate.update("""
                UPDATE ingestion_batch_delivery SET state='COMMITTED', inserted_rows=?, duplicate_rows=?,
                    rejected_rows=?, delivery_failed_rows=0, last_error=NULL, updated_at=CURRENT_TIMESTAMP
                WHERE job_id=? AND batch_id=? AND state='PENDING'
                """, inserted, duplicates, rejected, jobId, delivery.batchId());
        if (completed == 1) {
            int updated = jdbcTemplate.update("""
                    UPDATE data_upload_jobs SET published_rows=published_rows+?, inserted_rows=inserted_rows+?,
                        duplicate_rows=duplicate_rows+?, rejected_rows=rejected_rows+?, updated_date=CURRENT_TIMESTAMP
                    WHERE id=?::uuid
                    """, delivery.publishedRows(), inserted, duplicates, rejected, jobId);
            if (updated != 1) throw new IllegalStateException("Ingestion job missing while confirming batch " + delivery.batchId());
        } else {
            Delivery actual = load(jobId, delivery.batchId());
            if (actual == null || !actual.isCommitted())
                throw new IllegalStateException("Batch ledger could not be confirmed: " + delivery.batchId());
            if (actual.inserted()!=inserted || actual.duplicates()!=duplicates || actual.rejected()!=rejected)
                throw new IllegalArgumentException("Duplicate outcome conflicts with the original receipt");
        }
    }

    @Transactional
    public void failed(String jobId, Delivery delivery, String message) {
        String error = message == null ? "delivery not confirmed" : message.substring(0, Math.min(message.length(), 1000));
        int failed = jdbcTemplate.update("""
                UPDATE ingestion_batch_delivery SET state='FAILED', delivery_failed_rows=published_rows,
                    last_error=?, updated_at=CURRENT_TIMESTAMP
                WHERE job_id=? AND batch_id=? AND state='PENDING'
                """, error, jobId, delivery.batchId());
        if (failed == 1) {
            int updated = jdbcTemplate.update("""
                    UPDATE data_upload_jobs SET delivery_failed_rows=delivery_failed_rows+?, updated_date=CURRENT_TIMESTAMP
                    WHERE id=?::uuid
                    """, delivery.publishedRows(), jobId);
            if (updated != 1) throw new IllegalStateException("Ingestion job missing while recording failed batch " + delivery.batchId());
        }
    }

    private String batchId(List<Map<String, Object>> rows) {
        try {
            List<Map<String, Object>> canonical = rows.stream().map(row -> (Map<String, Object>) new TreeMap<>(row)).toList();
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(objectMapper.writeValueAsBytes(canonical));
            return HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not produce stable ingestion batch identity", exception);
        }
    }

    public record Delivery(String batchId, String state, int publishedRows, int inserted, int duplicates,
                           int rejected, int deliveryFailed) {
        public boolean isCommitted() { return "COMMITTED".equals(state); }
    }
}
