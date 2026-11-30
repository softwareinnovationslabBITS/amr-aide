package com.aide.ingestion.service;

import com.aide.ingestion.dto.SubmitIngestionRequest;
import com.aide.ingestion.reader.CsvTableReader;
import com.aide.ingestion.repository.IngestionTemplateRepository;
import com.aide.ingestion.transform.DataTransformer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
@Slf4j
public class StreamingIngestionRunner {

    private final IngestionTemplateRepository templateRepository;
    private final TaxonomyReferenceService referenceService;
    private final GroovySandboxRunner sandboxRunner;
    private final DeclarativeMappingExecutor declarativeExecutor;
    private final JobProgressService progressService;
    private final BatchDeliveryLedgerService batchLedger;
    private final QueuedBatchDeliveryService queuedDelivery;
    private final ClinicalJoinIndexService clinicalJoinIndex;
    private final ClinicalSourceStreamer clinicalSourceStreamer;

    private final CanonicalRecordEnricher canonicalRecordEnricher;
    private final IngestionMetricsService ingestionMetrics;
    private final CsvTableReader csvReader;
    private final com.aide.ingestion.reader.XlsxTableReader xlsxReader;
    private final IngestionJobLeaseService jobLeaseService;

    @Value("${surveillance.service.url}")
    private String surveillanceUrl;

    @Value("${clinical.service.url}")
    private String clinicalUrl;

    @Value("${genomic.service.url}")
    private String genomicUrl;

    @Value("${file.upload.dir:/shared/uploads}")
    private String uploadDir;

    @Value("${notification.service.url}")
    private String notificationServiceUrl;

    @Value("${ingestion.email-notifications-enabled:true}")
    private boolean emailNotificationsEnabled;

    @Value("${ingestion.batch.size:500}")
    private int batchSize = 500;

    private final RestTemplate restTemplate;

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.beans.factory.annotation.Qualifier("lifecycleRestTemplate")
    private RestTemplate lifecycleRestTemplate;

    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @Async
    public void runIngestionAsync(String jobId, SubmitIngestionRequest request, String traceId) {
        String workerId = UUID.randomUUID().toString();
        if (!jobLeaseService.claim(jobId, workerId)) {
            log.info("Skipping duplicate ingestion dispatch job={} worker={}", jobId, workerId);
            return;
        }
        try {
            runClaimedIngestion(jobId, request, traceId);
        } catch (IngestionJobLeaseService.LeaseLostException exception) {
            log.warn("Ingestion worker lost ownership job={} worker={}", jobId, workerId);
        } finally {
            jobLeaseService.release(jobId, workerId);
        }
    }

    private void runClaimedIngestion(String jobId, SubmitIngestionRequest request, String traceId) {
        jobLeaseService.assertOwned(jobId);
        long startTime = System.currentTimeMillis();
        log.info(
                "Starting background streaming ingestion job={} domain={} file={}",
                jobId,
                request.getDomain(),
                request.getFileName());

        dispatchJobNotification(
                jobId,
                request.getFileName(),
                request.getDomain(),
                request.getUploadedBy(),
                "STARTED",
                null,
                null,
                null,
                null);

        if (request.getStagedFilePath() == null || request.getStagedFilePath().isBlank()) {
            log.error("Staged file path is empty for job={}", jobId);
            progressService.updateProgress(jobId, "FAILED", 0, 0, 0, traceId);
            return;
        }

        java.nio.file.Path stagingPath =
                java.nio.file.Path.of(uploadDir, "staging").toAbsolutePath().normalize();
        java.nio.file.Path filePath =
                java.nio.file.Path.of(request.getStagedFilePath()).toAbsolutePath().normalize();

        if (!filePath.startsWith(stagingPath) || !java.nio.file.Files.exists(filePath)) {
            log.error(
                    "Staged file is invalid or outside staging directory: {}",
                    request.getStagedFilePath());
            progressService.updateProgress(jobId, "FAILED", 0, 0, 0, traceId);
            return;
        }

        File stagedFile = filePath.toFile();

        // 2. Compile Transformer
        DataTransformer compiledTransformer;
        try {
            String script =
                    request.getMappingPlan() != null
                                    && request.getMappingPlan().getTransformerScript() != null
                            ? request.getMappingPlan().getTransformerScript()
                            : request.getTransformerScript();
            compiledTransformer =
                    script != null && !script.isBlank() ? sandboxRunner.compileAuto(script) : null;
            if ((request.getMappingPlan() == null
                            || request.getMappingPlan().getSteps() == null
                            || request.getMappingPlan().getSteps().isEmpty())
                    && compiledTransformer == null) {
                throw new IllegalArgumentException(
                        "A mapping plan or Groovy transformer is required");
            }
        } catch (Exception ex) {
            log.error("Failed to prepare ingestion mapping", ex);
            progressService.updateProgress(jobId, "FAILED", 0, 0, 0, traceId);
            return;
        }
        final DataTransformer transformer = compiledTransformer;

        Map<String, Object> referenceMaps = referenceService.getReferenceMaps();
        int skipRows = progressService.getSavedCheckpoint(jobId);
        int targetTotalRows =
                (request.getTotalRows() != null && request.getTotalRows() > 0)
                        ? request.getTotalRows()
                        : 0;
        String lowerName = request.getFileName().toLowerCase(Locale.ROOT);
        if (targetTotalRows <= 0 && lowerName.endsWith(".csv")) {
            targetTotalRows = countDataLines(stagedFile);
            if (targetTotalRows > 0) {
                request.setTotalRows(targetTotalRows);
            }
        } else if (targetTotalRows <= 0 && lowerName.endsWith(".xlsx")) {
            try {
                targetTotalRows = xlsxReader.countRows(stagedFile);
                if (targetTotalRows > 0) {
                    request.setTotalRows(targetTotalRows);
                }
            } catch (Exception ex) {
                log.warn("Could not pre-count XLSX rows: {}", ex.getMessage());
            }
        }
        String domain =
                request.getDomain() != null
                        ? request.getDomain().toUpperCase(Locale.ROOT)
                        : "SURVEILLANCE";
        String targetBatchUrl = resolveBatchUrl(domain);

        AtomicInteger processed = new AtomicInteger(skipRows);
        AtomicInteger mapped = new AtomicInteger(progressService.getSavedMappedRows(jobId));
        AtomicInteger failed = new AtomicInteger(progressService.getSavedFailedRows(jobId));
        AtomicInteger discarded = new AtomicInteger(progressService.getSavedDiscardedRows(jobId));
        AtomicInteger rejected = new AtomicInteger(progressService.getSavedRejectedRows(jobId));
        AtomicInteger deliveryFailed =
                new AtomicInteger(progressService.getSavedDeliveryFailedRows(jobId));
        AtomicInteger persisted = new AtomicInteger(progressService.getSavedCommittedRows(jobId));
        List<Map<String, Object>> buffer = new ArrayList<>(batchSize);
        progressService.updateProgress(
                jobId,
                "RUNNING",
                skipRows,
                failed.get(),
                discarded.get(),
                mapped.get(),
                rejected.get(),
                targetTotalRows > 0 ? targetTotalRows : 1000,
                traceId);

        try {
            if (lowerName.endsWith(".zip")) {
                streamZipArchive(
                        stagedFile,
                        jobId,
                        domain,
                        transformer,
                        referenceMaps,
                        buffer,
                        processed,
                        mapped,
                        failed,
                        discarded,
                        rejected,
                        persisted,
                        targetBatchUrl,
                        traceId,
                        request,
                        skipRows);
            } else if (lowerName.endsWith(".xlsx")) {
                xlsxReader.streamRows(
                        stagedFile,
                        skipRows,
                        row -> {
                            handleRow(
                                    row,
                                    jobId,
                                    transformer,
                                    referenceMaps,
                                    buffer,
                                    processed,
                                    mapped,
                                    failed,
                                    discarded,
                                    rejected,
                                    persisted,
                                    targetBatchUrl,
                                    traceId,
                                    request);
                        });
            } else {
                csvReader.streamRows(
                        stagedFile,
                        skipRows,
                        parserSettings(request),
                        row -> {
                            handleRow(
                                    row,
                                    jobId,
                                    transformer,
                                    referenceMaps,
                                    buffer,
                                    processed,
                                    mapped,
                                    failed,
                                    discarded,
                                    rejected,
                                    persisted,
                                    targetBatchUrl,
                                    traceId,
                                    request);
                        });
            }

            // Flush remaining buffer
            if (!buffer.isEmpty()) {
                int flushCount = buffer.size();
                BatchDispatchOutcome outcome =
                        sendBatchToAnalyticalService(targetBatchUrl, buffer, jobId, request);
                accountBatchOutcome(outcome, persisted, rejected);
                buffer.clear();
            }

            long durationSeconds = (System.currentTimeMillis() - startTime) / 1000;
            int finalTotal =
                    (request.getTotalRows() != null && request.getTotalRows() > 0)
                            ? request.getTotalRows()
                            : processed.get();
            String ingestStatus =
                    classifyCompletion(
                            processed.get(),
                            persisted.get(),
                            failed.get(),
                            rejected.get(),
                            deliveryFailed.get());
            if ("FAILED".equals(ingestStatus)) {
                progressService.updateProgress(
                        jobId,
                        "FAILED",
                        processed.get(),
                        failed.get(),
                        discarded.get(),
                        mapped.get(),
                        rejected.get(),
                        finalTotal,
                        traceId);
                log.error(
                        "Streaming ingestion job={} failed with no committed rows input={}"
                                + " rowFailures={} rejected={} deliveryFailures={}",
                        jobId,
                        processed.get(),
                        failed.get(),
                        rejected.get(),
                        deliveryFailed.get());
                dispatchJobNotification(
                        jobId,
                        request.getFileName(),
                        request.getDomain(),
                        request.getUploadedBy(),
                        "FAILED",
                        processed.get(),
                        persisted.get(),
                        failed.get() + rejected.get() + deliveryFailed.get(),
                        durationSeconds);
            } else if ("PartiallyProcessed".equals(ingestStatus)) {
                progressService.updateProgress(
                        jobId,
                        "PartiallyProcessed",
                        processed.get(),
                        failed.get(),
                        discarded.get(),
                        mapped.get(),
                        rejected.get(),
                        finalTotal,
                        traceId);
                log.warn(
                        "Ingestion job={} completed with row issues status=PartiallyProcessed"
                                + " rowFailures={} rejected={} deliveryFailures={} committed={}",
                        jobId,
                        failed.get(),
                        rejected.get(),
                        deliveryFailed.get(),
                        persisted.get());
                dispatchJobNotification(
                        jobId,
                        request.getFileName(),
                        request.getDomain(),
                        request.getUploadedBy(),
                        "PARTIALLY_COMPLETED",
                        processed.get(),
                        persisted.get(),
                        failed.get() + rejected.get() + deliveryFailed.get(),
                        durationSeconds);
            } else if (!activateDataset(targetBatchUrl, jobId, domain, request)) {
                progressService.updateProgress(
                        jobId,
                        "FAILED",
                        processed.get(),
                        failed.get(),
                        discarded.get(),
                        mapped.get(),
                        rejected.get(),
                        finalTotal,
                        traceId);
                log.error(
                        "Ingestion job={} remains inactive because downstream activation/cache"
                                + " refresh was not confirmed",
                        jobId);
                dispatchJobNotification(
                        jobId,
                        request.getFileName(),
                        request.getDomain(),
                        request.getUploadedBy(),
                        "FAILED",
                        processed.get(),
                        persisted.get(),
                        failed.get() + rejected.get() + deliveryFailed.get(),
                        durationSeconds);
            } else {
                progressService.updateProgress(
                        jobId,
                        "PROCESSED",
                        processed.get(),
                        failed.get(),
                        discarded.get(),
                        mapped.get(),
                        rejected.get(),
                        finalTotal,
                        traceId);
                log.info(
                        "Streaming ingestion finished job={} inputs={} mapped={} committed={}"
                                + " rejected={} discarded={} rowFailures={}",
                        jobId,
                        processed.get(),
                        mapped.get(),
                        persisted.get(),
                        rejected.get(),
                        discarded.get(),
                        failed.get());
                dispatchJobNotification(
                        jobId,
                        request.getFileName(),
                        request.getDomain(),
                        request.getUploadedBy(),
                        "COMPLETED",
                        processed.get(),
                        persisted.get(),
                        failed.get(),
                        durationSeconds);
            }

        } catch (IngestionJobLeaseService.LeaseLostException exception) {
            log.warn("Stopping ingestion worker after lease loss job={}", jobId);
        } catch (InterruptedException ie) {
            log.info("Job {} was cancelled by user request", jobId);
            progressService.updateProgress(
                    jobId,
                    "CANCELLED",
                    processed.get(),
                    failed.get(),
                    discarded.get(),
                    mapped.get(),
                    rejected.get(),
                    processed.get(),
                    traceId);
            long durationSeconds = (System.currentTimeMillis() - startTime) / 1000;
            dispatchJobNotification(
                    jobId,
                    request.getFileName(),
                    request.getDomain(),
                    request.getUploadedBy(),
                    "CANCELLED",
                    processed.get(),
                    persisted.get(),
                    failed.get(),
                    durationSeconds);
        } catch (RuntimeException ex) {
            if (ex.getCause() instanceof InterruptedException) {
                log.info("Job {} was cancelled by user request", jobId);
                progressService.updateProgress(
                        jobId,
                        "CANCELLED",
                        processed.get(),
                        failed.get(),
                        discarded.get(),
                        mapped.get(),
                        rejected.get(),
                        processed.get(),
                        traceId);
                long durationSeconds = (System.currentTimeMillis() - startTime) / 1000;
                dispatchJobNotification(
                        jobId,
                        request.getFileName(),
                        request.getDomain(),
                        request.getUploadedBy(),
                        "CANCELLED",
                        processed.get(),
                        persisted.get(),
                        failed.get(),
                        durationSeconds);
                return;
            }
            log.error("Error during streaming ingestion for job={}", jobId, ex);
            deliveryFailed.set(progressService.getSavedDeliveryFailedRows(jobId));
            rejected.set(progressService.getSavedRejectedRows(jobId));
            progressService.updateProgress(
                    jobId,
                    "FAILED",
                    processed.get(),
                    failed.get(),
                    discarded.get(),
                    mapped.get(),
                    rejected.get(),
                    processed.get(),
                    traceId);
            long durationSeconds = (System.currentTimeMillis() - startTime) / 1000;
            dispatchJobNotification(
                    jobId,
                    request.getFileName(),
                    request.getDomain(),
                    request.getUploadedBy(),
                    "FAILED",
                    processed.get(),
                    persisted.get(),
                    failed.get(),
                    durationSeconds);
        } catch (Exception ex) {
            log.error("Error during streaming ingestion for job={}", jobId, ex);
            deliveryFailed.set(progressService.getSavedDeliveryFailedRows(jobId));
            rejected.set(progressService.getSavedRejectedRows(jobId));
            progressService.updateProgress(
                    jobId,
                    "FAILED",
                    processed.get(),
                    failed.get(),
                    discarded.get(),
                    mapped.get(),
                    rejected.get(),
                    processed.get(),
                    traceId);
            long durationSeconds = (System.currentTimeMillis() - startTime) / 1000;
            dispatchJobNotification(
                    jobId,
                    request.getFileName(),
                    request.getDomain(),
                    request.getUploadedBy(),
                    "FAILED",
                    processed.get(),
                    persisted.get(),
                    failed.get(),
                    durationSeconds);
        } finally {
            try {
                clinicalJoinIndex.clear(jobId);
            } catch (Exception exception) {
                log.warn(
                        "Could not clear clinical join staging job={}: {}",
                        jobId,
                        exception.getMessage());
            }
            if (transformer != null) {
                try {
                    transformer.close();
                } catch (Exception exception) {
                    log.warn(
                            "Could not close Groovy worker job={}: {}",
                            jobId,
                            exception.getMessage());
                }
            }
        }
    }

    static String classifyCompletion(
            int processedRows,
            int committedRows,
            int mappingFailures,
            int rejectedRows,
            int deliveryFailures) {
        boolean hasRowIssues = mappingFailures > 0 || rejectedRows > 0 || deliveryFailures > 0;
        if (committedRows == 0 && (processedRows > 0 || hasRowIssues)) return "FAILED";
        if (committedRows > 0 && hasRowIssues) return "PartiallyProcessed";
        return "PROCESSED";
    }

    private void dispatchJobNotification(
            String jobId,
            String fileName,
            String domain,
            String uploadedBy,
            String eventType,
            Integer totalRows,
            Integer persisted,
            Integer failed,
            Long durationSeconds) {
        if (!emailNotificationsEnabled) {
            log.debug(
                    "Skipping ingestion {} email because notifications are disabled for job={}",
                    eventType,
                    jobId);
            return;
        }
        if (uploadedBy == null || uploadedBy.isBlank()) return;
        String recipient = uploadedBy.contains("@") ? uploadedBy.trim() : "admin@amr.dev";
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("toEmail", recipient);
            payload.put("jobId", jobId);
            payload.put("fileName", fileName);
            payload.put("domain", domain);
            payload.put("eventType", eventType);
            payload.put("totalRows", totalRows);
            payload.put("persistedRows", persisted);
            payload.put("failedRows", failed);
            payload.put("durationSeconds", durationSeconds);

            HttpHeaders headers = new HttpHeaders();
            headers.set("X-User-ID", "ingestion-service");
            headers.set("X-User-Role", "SERVICE");
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);
            restTemplate.postForEntity(
                    notificationServiceUrl + "/api/notifications/events/ingestion",
                    entity,
                    Void.class);
            log.info("Dispatched ingestion {} email to {} for job={}", eventType, recipient, jobId);
        } catch (Exception ex) {
            log.warn(
                    "Failed to dispatch ingestion notification to {}: {}",
                    recipient,
                    ex.getMessage());
        }
    }

    private void handleRow(
            Map<String, Object> row,
            String jobId,
            DataTransformer transformer,
            Map<String, Object> referenceMaps,
            List<Map<String, Object>> buffer,
            AtomicInteger processed,
            AtomicInteger mapped,
            AtomicInteger failed,
            AtomicInteger discarded,
            AtomicInteger rejected,
            AtomicInteger persisted,
            String targetBatchUrl,
            String traceId,
            SubmitIngestionRequest request) {

        checkPauseAndCancel(
                jobId,
                buffer,
                targetBatchUrl,
                request,
                processed,
                mapped,
                failed,
                discarded,
                rejected,
                persisted,
                traceId);

        int sourceOrdinal = processed.incrementAndGet();
        try {
            List<Map<String, Object>> canonicalRows =
                    transform(
                            row,
                            transformer,
                            referenceMaps,
                            request.getMappingPlan(),
                            request.getDomain());
            if (canonicalRows != null && !canonicalRows.isEmpty()) {
                mapped.addAndGet(canonicalRows.size());
                for (Map<String, Object> cr : canonicalRows) {
                    Map<String, Object> sanitized =
                            transformer == null
                                    ? new LinkedHashMap<>(cr)
                                    : transformer.sanitizeRow(cr);
                    attachDatasetIdentity(sanitized, jobId);
                    sanitized.put("__ingestion_source_ordinal", sourceOrdinal);
                    buffer.add(sanitized);
                }
            } else {
                validateEmptySurveillanceRow(row, request.getDomain());
                discarded.incrementAndGet();
            }
            int current = sourceOrdinal;

            if (buffer.size() >= batchSize) {
                int count = buffer.size();
                BatchDispatchOutcome outcome =
                        sendBatchToAnalyticalService(targetBatchUrl, buffer, jobId, request);
                accountBatchOutcome(outcome, persisted, rejected);
                buffer.clear();
                int total =
                        (request.getTotalRows() != null && request.getTotalRows() > 0)
                                ? request.getTotalRows()
                                : Math.max(current, 1000);
                progressService.updateProgress(
                        jobId,
                        "RUNNING",
                        current,
                        failed.get(),
                        discarded.get(),
                        mapped.get(),
                        rejected.get(),
                        total,
                        traceId);
            } else if (sourceOrdinal % Math.max(batchSize, 1) == 0) {
                int total =
                        (request.getTotalRows() != null && request.getTotalRows() > 0)
                                ? request.getTotalRows()
                                : sourceOrdinal;
                progressService.updateProgress(
                        jobId,
                        "RUNNING",
                        sourceOrdinal,
                        failed.get(),
                        discarded.get(),
                        mapped.get(),
                        rejected.get(),
                        total,
                        traceId);
            }
        } catch (Exception ex) {
            if (ex instanceof BatchDeliveryException deliveryException) throw deliveryException;
            int rowFailureCount = failed.incrementAndGet();
            if (rowFailureCount <= 10) {
                log.warn(
                        "Input row mapping failed job={} sourceRow={} reason={}",
                        jobId,
                        sourceOrdinal,
                        ex.getMessage());
            } else if (rowFailureCount == 11) {
                log.warn("Further row mapping errors suppressed job={}", jobId);
            }
            if (sourceOrdinal % Math.max(batchSize, 1) == 0) {
                int total =
                        (request.getTotalRows() != null && request.getTotalRows() > 0)
                                ? request.getTotalRows()
                                : sourceOrdinal;
                progressService.updateProgress(
                        jobId,
                        "RUNNING",
                        sourceOrdinal,
                        failed.get(),
                        discarded.get(),
                        mapped.get(),
                        rejected.get(),
                        total,
                        traceId);
            }
            log.debug("Row processing error in runner: {}", ex.getMessage());
        }
    }

    private void streamZipArchive(
            File zipFile,
            String jobId,
            String domain,
            DataTransformer transformer,
            Map<String, Object> referenceMaps,
            List<Map<String, Object>> buffer,
            AtomicInteger processed,
            AtomicInteger mapped,
            AtomicInteger failed,
            AtomicInteger discarded,
            AtomicInteger rejected,
            AtomicInteger persisted,
            String targetBatchUrl,
            String traceId,
            SubmitIngestionRequest request,
            int skipRows)
            throws Exception {

        clinicalSourceStreamer.stream(
                zipFile,
                jobId,
                domain,
                request.getMappingPlan(),
                parserSettings(request),
                skipRows,
                bundle ->
                        handleRow(
                                bundle,
                                jobId,
                                transformer,
                                referenceMaps,
                                buffer,
                                processed,
                                mapped,
                                failed,
                                discarded,
                                rejected,
                                persisted,
                                targetBatchUrl,
                                traceId,
                                request));
    }

    private List<Map<String, Object>> transform(
            Map<String, Object> input,
            DataTransformer transformer,
            Map<String, Object> referenceMaps,
            com.aide.ingestion.dto.MappingPlanDto plan,
            String domain) {
        List<Map<String, Object>> rows;
        if (plan != null && plan.getSteps() != null && !plan.getSteps().isEmpty()) {
            rows = declarativeExecutor.execute(plan, input);
        } else {
            rows = List.of(new LinkedHashMap<>(input));
        }
        List<Map<String, Object>> output = new ArrayList<>();
        if (transformer == null) {
            output.addAll(rows);
        } else {
            for (Map<String, Object> row : rows) {
                List<Map<String, Object>> transformed = transformer.transform(row, referenceMaps);
                if (transformed != null) output.addAll(transformed);
            }
        }
        canonicalRecordEnricher.enrich(
                domain,
                "CLINICAL".equalsIgnoreCase(domain)
                        ? ClinicalSourceBindings.enrichmentInput(input, plan)
                        : input,
                output,
                referenceMaps);
        if ("CLINICAL".equalsIgnoreCase(domain))
            output.forEach(
                    row -> {
                        ClinicalSourceBindings.applyContext(input, row, plan);
                        ClinicalSourceBindings.validate(input, row, plan);
                    });
        for (Map<String, Object> row : output) {
            CanonicalRecordValidator.validate(domain, row);
            ClinicalMappingCoverageValidator.validate(domain, input, row);
            SurveillanceMappingCoverageValidator.validate(domain, input, row, referenceMaps);
        }
        return output;
    }

    static void validateEmptySurveillanceRow(Map<String, Object> row, String domain) {
        if (!"SURVEILLANCE".equalsIgnoreCase(domain) || row == null) return;
        Object isolateId =
                sourceValue(
                        row,
                        "isolate id",
                        "isolateId",
                        "isolate_id",
                        "sample id",
                        "sampleId",
                        "sample",
                        "strain",
                        "id");
        Object organism = sourceValue(row, "species", "organism", "pathogen", "bacteria");
        Object country = sourceValue(row, "country", "nation", "location");
        if (hasSourceValue(isolateId)
                && hasSourceValue(organism)
                && hasSourceValue(country)
                && !hasSourceValue(
                        sourceValue(row, "year", "collection year", "isolation year", "date"))) {
            throw new IllegalArgumentException(
                    "Missing mandatory source field [Year] for Surveillance isolate " + isolateId);
        }
    }

    private static Object sourceValue(Map<String, Object> row, String... aliases) {
        for (String alias : aliases) {
            String expected = alias.replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                String key = entry.getKey();
                if (key != null
                        && key.replaceAll("[^A-Za-z0-9]", "")
                                .toLowerCase(Locale.ROOT)
                                .equals(expected)) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    private static boolean hasSourceValue(Object value) {
        if (value == null) return false;
        String normalized = value.toString().trim();
        return !normalized.isEmpty()
                && !"-".equals(normalized)
                && !"null".equalsIgnoreCase(normalized)
                && !"na".equalsIgnoreCase(normalized)
                && !"n/a".equalsIgnoreCase(normalized);
    }

    static void attachDatasetIdentity(Map<String, Object> row, String jobId) {
        row.put("sourceUploadId", jobId);
        row.put("jobId", jobId);
    }

    private void checkPauseAndCancel(
            String jobId,
            List<Map<String, Object>> buffer,
            String targetBatchUrl,
            SubmitIngestionRequest request,
            AtomicInteger processed,
            AtomicInteger mapped,
            AtomicInteger failed,
            AtomicInteger discarded,
            AtomicInteger rejected,
            AtomicInteger persisted,
            String traceId) {
        jobLeaseService.assertLocallyOwned(jobId);
        String control = progressService.checkControl(jobId);
        if ("CANCEL".equalsIgnoreCase(control)) {
            flushControlBoundary(
                    jobId,
                    buffer,
                    targetBatchUrl,
                    request,
                    processed,
                    mapped,
                    failed,
                    discarded,
                    rejected,
                    persisted,
                    traceId);
            throw new RuntimeException(new InterruptedException("Job was cancelled"));
        }
        if (!"PAUSE".equalsIgnoreCase(control)) return;

        flushControlBoundary(
                jobId,
                buffer,
                targetBatchUrl,
                request,
                processed,
                mapped,
                failed,
                discarded,
                rejected,
                persisted,
                traceId);
        int total =
                request.getTotalRows() != null && request.getTotalRows() > 0
                        ? request.getTotalRows()
                        : Math.max(processed.get(), 1);
        progressService.updateProgress(
                jobId,
                "PAUSED",
                processed.get(),
                failed.get(),
                discarded.get(),
                mapped.get(),
                rejected.get(),
                total,
                traceId);
        while ("PAUSE".equalsIgnoreCase(progressService.checkControl(jobId))) {
            try {
                Thread.sleep(250);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(ex);
            }
        }
        if ("CANCEL".equalsIgnoreCase(progressService.checkControl(jobId))) {
            throw new RuntimeException(new InterruptedException("Job was cancelled"));
        }
        progressService.updateProgress(
                jobId,
                "RUNNING",
                processed.get(),
                failed.get(),
                discarded.get(),
                mapped.get(),
                rejected.get(),
                total,
                traceId);
    }

    private void flushControlBoundary(
            String jobId,
            List<Map<String, Object>> buffer,
            String targetBatchUrl,
            SubmitIngestionRequest request,
            AtomicInteger processed,
            AtomicInteger mapped,
            AtomicInteger failed,
            AtomicInteger discarded,
            AtomicInteger rejected,
            AtomicInteger persisted,
            String traceId) {
        if (buffer == null || buffer.isEmpty()) return;
        BatchDispatchOutcome outcome =
                sendBatchToAnalyticalService(targetBatchUrl, buffer, jobId, request);
        accountBatchOutcome(outcome, persisted, rejected);
        buffer.clear();
        int total =
                request.getTotalRows() != null && request.getTotalRows() > 0
                        ? request.getTotalRows()
                        : Math.max(processed.get(), 1);
        progressService.updateProgress(
                jobId,
                "RUNNING",
                processed.get(),
                failed.get(),
                discarded.get(),
                mapped.get(),
                rejected.get(),
                total,
                traceId);
    }

    private BatchDispatchOutcome sendBatchToAnalyticalService(
            String targetUrl,
            List<Map<String, Object>> batch,
            String jobId,
            SubmitIngestionRequest request) {
        if ("CLINICAL".equalsIgnoreCase(request.getDomain())
                || "SURVEILLANCE".equalsIgnoreCase(request.getDomain())) {
            return sendQueuedBatch(batch, jobId, request);
        }
        if (batch == null || batch.isEmpty()) return new BatchDispatchOutcome(0, 0, 0, 0, false);
        jobLeaseService.assertOwned(jobId);
        BatchDeliveryLedgerService.Delivery delivery = batchLedger.start(jobId, batch);
        if (delivery.isCommitted()) {
            return new BatchDispatchOutcome(
                    delivery.inserted() + delivery.duplicates(),
                    delivery.rejected(),
                    delivery.publishedRows(),
                    delivery.deliveryFailed(),
                    false);
        }
        if ("FAILED".equals(delivery.state())) {
            throw new BatchDeliveryException(
                    "Batch was previously marked as delivery failed: " + delivery.batchId(), null);
        }
        HttpHeaders headers = buildUserHeaders(request);
        headers.set("X-Ingestion-Batch-ID", delivery.batchId());
        List<Map<String, Object>> publishedBatch =
                batch.stream()
                        .map(
                                row -> {
                                    Map<String, Object> published = new LinkedHashMap<>(row);
                                    published.remove("__ingestion_source_ordinal");
                                    return published;
                                })
                        .toList();
        HttpEntity<List<Map<String, Object>>> entity = new HttpEntity<>(publishedBatch, headers);
        Exception lastError = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                ResponseEntity<Map> response =
                        restTemplate.postForEntity(targetUrl, entity, Map.class);
                Map<?, ?> body = response.getBody();
                if (!response.getStatusCode().is2xxSuccessful() || body == null) {
                    throw new IllegalStateException(
                            "Analytical service did not confirm batch commit, status="
                                    + response.getStatusCode());
                }
                int inserted = number(body.get("inserted"));
                int duplicates = number(body.get("duplicates"));
                int rejected = number(body.get("rejected"));
                if (inserted < 0
                        || duplicates < 0
                        || rejected < 0
                        || inserted + duplicates + rejected != batch.size()) {
                    throw new IllegalStateException(
                            "Invalid downstream batch accounting, expected=" + batch.size());
                }
                batchLedger.committed(jobId, delivery, inserted, duplicates, rejected);
                ingestionMetrics.recordBatch(
                        request.getDomain(), batch.size(), inserted, duplicates, rejected, 0);
                log.info(
                        "Downstream batch commit confirmed job={} batch={} inserted={}"
                                + " duplicates={} rejected={}",
                        jobId,
                        delivery.batchId(),
                        inserted,
                        duplicates,
                        rejected);
                return new BatchDispatchOutcome(
                        inserted + duplicates, rejected, batch.size(), 0, true);
            } catch (Exception ex) {
                lastError = ex;
                if (attempt < 3) {
                    try {
                        Thread.sleep(attempt * 500L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new BatchDeliveryException(
                                "Interrupted while retrying batch delivery " + delivery.batchId(),
                                interrupted);
                    }
                }
            }
        }
        batchLedger.failed(
                jobId, delivery, lastError == null ? "delivery failed" : lastError.getMessage());
        ingestionMetrics.recordBatch(request.getDomain(), 0, 0, 0, 0, batch.size());
        log.error(
                "Synchronous analytical batch commit failed job={} batch={} size={} target={}: {}",
                jobId,
                delivery.batchId(),
                batch.size(),
                targetUrl,
                lastError == null ? "unknown failure" : lastError.getMessage());
        throw new BatchDeliveryException(
                "Batch delivery was not confirmed for job="
                        + jobId
                        + " batch="
                        + delivery.batchId(),
                lastError);
    }

    private BatchDispatchOutcome sendQueuedBatch(
            List<Map<String, Object>> batch, String jobId, SubmitIngestionRequest request) {
        if (batch == null || batch.isEmpty()) return new BatchDispatchOutcome(0, 0, 0, 0, false);
        try {
            var confirmation = queuedDelivery.deliver(batch, jobId, request.getDomain());
            var receipt = confirmation.delivery();
            if (confirmation.newlyCommitted()) {
                ingestionMetrics.recordBatch(
                        request.getDomain(),
                        batch.size(),
                        receipt.inserted(),
                        receipt.duplicates(),
                        receipt.rejected(),
                        0);
            }
            return new BatchDispatchOutcome(
                    receipt.inserted() + receipt.duplicates(),
                    receipt.rejected(),
                    receipt.publishedRows(),
                    receipt.deliveryFailed(),
                    confirmation.newlyCommitted());
        } catch (RuntimeException exception) {
            if (exception.getCause() instanceof InterruptedException) throw exception;
            throw new BatchDeliveryException(
                    "Queued analytical batch was not confirmed for job=" + jobId, exception);
        }
    }

    private HttpHeaders buildUserHeaders(SubmitIngestionRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(
                "X-User-ID",
                request != null && request.getUserId() != null ? request.getUserId() : "1");
        headers.set(
                "X-User-Role",
                request != null && request.getUserRole() != null ? request.getUserRole() : "ADMIN");
        headers.set(
                "X-User-Email",
                request != null && request.getUserEmail() != null
                        ? request.getUserEmail()
                        : (request != null && request.getUploadedBy() != null
                                ? request.getUploadedBy()
                                : "admin@amr.dev"));
        return headers;
    }

    private int number(Object value) {
        if (value instanceof Number number) return number.intValue();
        try {
            return Integer.parseInt(Objects.toString(value, "-1"));
        } catch (Exception ex) {
            return -1;
        }
    }

    private boolean activateDataset(
            String batchUrl, String jobId, String domain, SubmitIngestionRequest request) {
        jobLeaseService.assertOwned(jobId);
        if ("GENOMIC".equalsIgnoreCase(domain)) return false;
        String url =
                batchUrl.substring(0, batchUrl.indexOf("/api/"))
                        + ("CLINICAL".equalsIgnoreCase(domain)
                                ? "/api/clinical/datasets/"
                                : "/api/surveillance/datasets/")
                        + jobId
                        + "/activation?active=true";
        try {
            ResponseEntity<Map> response =
                    lifecycleRestTemplate.exchange(
                            url,
                            HttpMethod.PUT,
                            new HttpEntity<>(buildUserHeaders(request)),
                            Map.class);
            if (!response.getStatusCode().is2xxSuccessful()) return false;
            Map<?, ?> body = response.getBody();
            return body != null && Boolean.TRUE.equals(body.get("active"));
        } catch (Exception ex) {
            log.error(
                    "Dataset activation was not confirmed job={} domain={}: {}",
                    jobId,
                    domain,
                    ex.getMessage());
            return false;
        }
    }

    private void accountBatchOutcome(
            BatchDispatchOutcome outcome, AtomicInteger persisted, AtomicInteger rejected) {
        if (!outcome.newlyCommitted()) return;
        persisted.addAndGet(outcome.committedRows());
        rejected.addAndGet(outcome.rejectedRows());
    }

    private record BatchDispatchOutcome(
            int committedRows,
            int rejectedRows,
            int publishedRows,
            int deliveryFailedRows,
            boolean newlyCommitted) {}

    private static final class BatchDeliveryException extends RuntimeException {
        private BatchDeliveryException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private Map<String, ?> parserSettings(SubmitIngestionRequest request) {
        return request == null || request.getMappingPlan() == null
                ? Collections.emptyMap()
                : request.getMappingPlan().getParserSettings();
    }

    private String resolveBatchUrl(String domain) {
        if ("CLINICAL".equalsIgnoreCase(domain)) {
            return clinicalUrl + "/api/clinical/ingest/batch";
        } else if ("GENOMIC".equalsIgnoreCase(domain)) {
            return genomicUrl + "/api/genomic/ingest/batch";
        }
        return surveillanceUrl + "/api/surveillance/ingest/batch";
    }

    public static int countDataLines(File file) {
        if (file == null || !file.exists() || !file.isFile()) return 0;
        try (InputStream is = new BufferedInputStream(new FileInputStream(file), 65536)) {
            byte[] c = new byte[65536];
            int count = 0;
            int readChars;
            boolean endsWithoutNewline = false;
            while ((readChars = is.read(c)) != -1) {
                for (int i = 0; i < readChars; ++i) {
                    if (c[i] == '\n') ++count;
                }
                endsWithoutNewline = (readChars > 0 && c[readChars - 1] != '\n');
            }
            if (endsWithoutNewline) ++count;
            return Math.max(0, count - 1);
        } catch (Exception e) {
            log.warn(
                    "Could not pre-count data lines in file {}: {}",
                    file.getName(),
                    e.getMessage());
            return 0;
        }
    }
}
