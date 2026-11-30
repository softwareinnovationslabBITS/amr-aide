package com.aide.ingestion.service;

import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.aide.ingestion.dto.MappingPlanDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class MappingApprovalService {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper canonicalMapper;
    private final long ttlSeconds;

    public MappingApprovalService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper,
            @Value("${ingestion.mapping-approval.ttl-seconds:7200}") long ttlSeconds) {
        if (ttlSeconds < 60) throw new IllegalArgumentException("Mapping approval TTL must be at least 60 seconds");
        this.jdbcTemplate = jdbcTemplate;
        this.canonicalMapper = objectMapper.copy()
                .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
                .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
        this.ttlSeconds = ttlSeconds;
    }

    public String issue(String stagedFilePath, String domain, MappingPlanDto plan) {
        requireApprovedPlan(plan);
        UUID id = UUID.randomUUID();
        String path = normalizePath(stagedFilePath);
        String normalizedDomain = normalizeDomain(domain);
        String sourceFingerprint = plan.getSourceFingerprint();
        String planHash = hashPlan(plan);
        jdbcTemplate.update("""
                INSERT INTO ingestion_mapping_approval
                    (approval_id, staged_file_path, domain, source_fingerprint, mapping_plan_hash, expires_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP + (? * INTERVAL '1 second'))
                """, id, path, normalizedDomain, sourceFingerprint, planHash, ttlSeconds);
        log.info("Issued mapping approval id={} domain={} expiresInSeconds={}", id, normalizedDomain, ttlSeconds);
        return id.toString();
    }

    public void verify(String approvalId, String stagedFilePath, String domain, String currentSchemaFingerprint,
                       MappingPlanDto plan) {
        requireApprovedPlan(plan);
        UUID id;
        try { id = UUID.fromString(approvalId); }
        catch (Exception exception) { throw new IllegalArgumentException("A valid server-issued mapping approval is required"); }
        List<Map<String, Object>> matches = jdbcTemplate.queryForList("""
                SELECT staged_file_path, domain, source_fingerprint, mapping_plan_hash, expires_at
                FROM ingestion_mapping_approval WHERE approval_id = ?
                """, id);
        if (matches.isEmpty()) throw new IllegalArgumentException("Mapping approval was not found or has expired; review the mapping again");
        Map<String, Object> row = matches.get(0);
        Timestamp expiresAt = (Timestamp) row.get("expires_at");
        boolean valid = expiresAt != null && expiresAt.toLocalDateTime().isAfter(LocalDateTime.now())
                && normalizePath(stagedFilePath).equals(row.get("staged_file_path"))
                && normalizeDomain(domain).equals(row.get("domain"))
                && currentSchemaFingerprint.equals(row.get("source_fingerprint"))
                && currentSchemaFingerprint.equals(plan.getSourceFingerprint())
                && constantTimeEquals(hashPlan(plan), String.valueOf(row.get("mapping_plan_hash")));
        if (!valid) throw new IllegalArgumentException("The approved source schema or mapping no longer matches this submission; review the mapping again");
        log.info("Verified mapping approval id={} domain={}", id, normalizeDomain(domain));
    }

    @Scheduled(fixedDelayString = "${ingestion.mapping-approval.cleanup-interval-ms:600000}")
    public void removeExpiredApprovals() {
        int removed = jdbcTemplate.update("DELETE FROM ingestion_mapping_approval WHERE expires_at <= CURRENT_TIMESTAMP");
        if (removed > 0) log.info("Removed expired mapping approvals count={}", removed);
    }

    private void requireApprovedPlan(MappingPlanDto plan) {
        if (plan == null || plan.getVersion() < 1 || plan.getSourceFingerprint() == null || plan.getSourceFingerprint().isBlank()) {
            throw new IllegalArgumentException("A versioned mapping plan bound to a source schema is required");
        }
        if (plan.getValidation() == null || !plan.getValidation().isPassed()) {
            throw new IllegalArgumentException("The mapping plan must pass preview validation before it can be approved");
        }
    }

    private String hashPlan(MappingPlanDto plan) {
        try {
            byte[] serialized = canonicalMapper.writeValueAsBytes(plan);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(serialized));
        } catch (Exception exception) {
            throw new IllegalArgumentException("Could not verify the submitted mapping plan", exception);
        }
    }

    private boolean constantTimeEquals(String left, String right) {
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    private String normalizePath(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("A staged source file is required");
        return Path.of(value).toAbsolutePath().normalize().toString();
    }

    private String normalizeDomain(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("An ingestion domain is required");
        return value.trim().toUpperCase(Locale.ROOT);
    }
}
