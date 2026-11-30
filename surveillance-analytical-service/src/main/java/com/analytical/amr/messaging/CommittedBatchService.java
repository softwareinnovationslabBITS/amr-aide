package com.analytical.amr.messaging;

import com.analytical.amr.dto.ingest.CanonicalSurveillanceRecordDto;
import com.analytical.amr.service.SurveillanceBatchIngestService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.security.MessageDigest;
import java.util.*;

/** Database records and the original batch outcome commit in the same transaction. */
@Service
@RequiredArgsConstructor
public class CommittedBatchService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final PlatformTransactionManager transactionManager;
    private final SurveillanceBatchIngestService ingestion;

    public Map<String,Object> persist(JsonNode envelope) throws Exception {
        String job = envelope.path("jobId").asText(), batch = envelope.path("batchId").asText();
        UUID.fromString(job);
        if (!batch.matches("[a-f0-9]{64}")) throw new IllegalArgumentException("Invalid batch identity");
        if (!envelope.path("records").isArray() || envelope.path("records").isEmpty())
            throw new IllegalArgumentException("Batch records must be a nonempty array");
        List<CanonicalSurveillanceRecordDto> records = mapper.convertValue(envelope.get("records"), new TypeReference<List<CanonicalSurveillanceRecordDto>>() { });
        for (var record : records) if (!(job.equals(String.valueOf(record.getSourceUploadId())))) throw new IllegalArgumentException("Record belongs to another job");
        Object canonical = mapper.convertValue(envelope.get("records"), Object.class);
        String payloadHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
                mapper.copy().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true).writeValueAsBytes(canonical)));
        try {
            return new TransactionTemplate(transactionManager).execute(status -> {
                jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", rs -> { }, job);
                var stored = jdbc.queryForList("SELECT payload_hash, outcome::text FROM ingestion_internal.batch_receipt WHERE job_id=?::uuid AND batch_id=?", job, batch);
                if (!stored.isEmpty()) {
                    if (!payloadHash.equals(stored.get(0).get("payload_hash"))) throw new IllegalArgumentException("Batch identity reused with different records");
                    try { return mapper.readValue(stored.get(0).get("outcome").toString(), new TypeReference<LinkedHashMap<String,Object>>() { }); }
                    catch (java.io.IOException exception) { throw new IllegalStateException("Stored batch receipt is invalid", exception); }
                }
                if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM ingestion_internal.dataset_tombstone WHERE job_id=?::uuid)",Boolean.class,job)))
                    throw new IllegalArgumentException("Dataset was deleted; late batches are rejected");
                var result = ingestion.ingestBatch(records);
                if ((long)result.getInserted() + result.getDuplicates() + result.getRejected() != records.size())
                    throw new IllegalStateException("Analytical result does not account for every input");
                Map<String,Object> outcome = Map.of("jobId", job, "batchId", batch, "status", "COMMITTED",
                        "inserted", result.getInserted(), "duplicates", result.getDuplicates(), "rejected", result.getRejected());
                try { jdbc.update("INSERT INTO ingestion_internal.batch_receipt(job_id, batch_id, payload_hash, outcome) VALUES (?::uuid, ?, ?, ?::jsonb)",
                        job, batch, payloadHash, mapper.writeValueAsString(outcome)); }
                catch (java.io.IOException exception) { throw new IllegalStateException("Cannot write analytical outcome", exception); }
                return outcome;
            });
        } catch (RuntimeException exception) {
            ingestion.clearLookupCaches();
            throw exception;
        }
    }
}
