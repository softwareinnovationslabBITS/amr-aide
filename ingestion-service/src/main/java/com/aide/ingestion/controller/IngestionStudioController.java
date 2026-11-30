package com.aide.ingestion.controller;

import com.aide.ingestion.dto.*;
import com.aide.ingestion.service.AgenticMapperService;
import com.aide.ingestion.service.FileProfilerService;
import com.aide.ingestion.service.MappingApprovalService;
import com.aide.ingestion.service.SourceSchemaFingerprintService;
import com.aide.ingestion.service.StreamingIngestionRunner;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.*;

/**
 * REST controller for the 5-step Ingestion Studio. Handles file staging, intelligent AI
 * auto-mapping, sandboxed live preview, conversational mapping refinement, and job execution.
 */
@RestController
@RequestMapping("/api/ingestion")
@RequiredArgsConstructor
@Slf4j
public class IngestionStudioController {

    private final AgenticMapperService mapperService;
    private final com.aide.ingestion.service.PreviewFeedbackService previewFeedbackService;
    private final StreamingIngestionRunner streamingRunner;
    private final FileProfilerService fileProfiler;
    private final com.aide.ingestion.service.DataUploadService dataUploadService;
    private final com.aide.ingestion.repository.IngestionTemplateRepository templateRepository;
    private final ObjectMapper objectMapper;
    private final MappingApprovalService mappingApprovalService;
    private final SourceSchemaFingerprintService schemaFingerprintService;
    private final com.aide.ingestion.service.StagedInputRetentionService
            stagedInputRetentionService;
    private final com.aide.ingestion.service.ClinicalArchivePlanner clinicalArchivePlanner;

    @Value("${file.upload.dir:/shared/uploads}")
    private String uploadDir;

    private MappingPlanDto mappingPlanForTemplate(String templateId) {
        if (templateId == null || templateId.isBlank() || "AUTO".equalsIgnoreCase(templateId))
            return null;
        return templateRepository
                .findById(templateId.trim())
                .map(
                        template -> {
                            try {
                                if (template.getMappingPlan() == null
                                        || template.getMappingPlan().isBlank()) return null;
                                return objectMapper.readValue(
                                        template.getMappingPlan(), MappingPlanDto.class);
                            } catch (Exception exception) {
                                throw new IllegalArgumentException(
                                        "Saved mapping plan is invalid for template " + templateId,
                                        exception);
                            }
                        })
                .orElse(null);
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(
                Map.of(
                        "status", "UP",
                        "service", "AMR Ingestion Service",
                        "version", "1.0.0"));
    }

    /**
     * Step 1: Uploads and stages the file completely to the server. Returns staged file metadata
     * and location once physical transfer is complete.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/stage", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> stageFile(@RequestPart("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Uploaded file is empty"));
        }

        String rawOriginalName =
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "dataset.csv";
        String originalName = java.nio.file.Path.of(rawOriginalName).getFileName().toString();
        log.info("Receiving file upload to stage: name={}, size={}", originalName, file.getSize());

        try {
            File stagingDir = new File(uploadDir, "staging");
            if (!stagingDir.exists()) stagingDir.mkdirs();

            if (!originalName.toLowerCase(Locale.ROOT).endsWith(".csv")
                    && !originalName.toLowerCase(Locale.ROOT).endsWith(".zip")
                    && !originalName.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
                return ResponseEntity.badRequest()
                        .body(
                                Map.of(
                                        "message",
                                        "Upload one CSV/XLSX for Surveillance or a ZIP of CSV tables for"
                                                + " Clinical."));
            }
            String stagedFileId = UUID.randomUUID().toString();
            String stagedName = stagedFileId + "_" + originalName;
            File stagedFile = new File(stagingDir, stagedName);

            try (InputStream is = file.getInputStream();
                    OutputStream os = new FileOutputStream(stagedFile)) {
                is.transferTo(os);
            }

            log.info(
                    "File staged successfully: path={}, size={}",
                    stagedFile.getAbsolutePath(),
                    stagedFile.length());
            return ResponseEntity.ok(
                    StageFileResponse.builder()
                            .stagedFileId(stagedFileId)
                            .stagedFilePath(stagedFile.getAbsolutePath())
                            .fileName(originalName)
                            .fileSizeBytes(stagedFile.length())
                            .message("File uploaded and staged successfully")
                            .build());
        } catch (Exception ex) {
            log.error("Failed to stage file upload", ex);
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Staging error: " + ex.getMessage()));
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/stage/{stagedFileId}")
    public ResponseEntity<?> discardStagedFile(@PathVariable String stagedFileId) {
        try {
            boolean discarded =
                    stagedInputRetentionService.discardUnclaimedStagedFile(stagedFileId);
            return discarded
                    ? ResponseEntity.ok(Map.of("stagedFileId", stagedFileId, "discarded", true))
                    : ResponseEntity.notFound().build();
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
        } catch (IllegalStateException exception) {
            return ResponseEntity.status(409).body(Map.of("message", exception.getMessage()));
        }
    }

    private String stagedFileId(String stagedFilePath) {
        if (stagedFilePath == null) return null;
        String fileName = java.nio.file.Path.of(stagedFilePath).getFileName().toString();
        int separator = fileName.indexOf('_');
        if (separator <= 0) return null;
        try {
            return UUID.fromString(fileName.substring(0, separator)).toString();
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /**
     * Step 2: Profiles the staged file (min, max, unique values, null counts) and executes template
     * or AI mapping to return the live preview.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/inspect-profile")
    public ResponseEntity<?> inspectProfileAndMap(@RequestBody InspectProfileRequest request) {
        if (request == null
                || request.getStagedFilePath() == null
                || request.getStagedFilePath().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Staged file path is required"));
        }

        log.info(
                "Inspect profile and map request for path={} domain={} template={}",
                request.getStagedFilePath(),
                request.getDomain(),
                request.getTemplateId());

        try {
            java.nio.file.Path stagingPath =
                    java.nio.file.Path.of(uploadDir, "staging").toAbsolutePath().normalize();
            java.nio.file.Path filePath =
                    java.nio.file.Path.of(request.getStagedFilePath()).toAbsolutePath().normalize();

            if (!filePath.startsWith(stagingPath) || !java.nio.file.Files.exists(filePath)) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "Invalid or missing staged file path"));
            }

            File stagedFile = filePath.toFile();
            com.aide.ingestion.service.IngestionInputContract.validate(
                    request.getDomain(), stagedFile.getName());
            MappingPlanDto mappingPlan = mappingPlanForTemplate(request.getTemplateId());
            FileProfileDto profile =
                    fileProfiler.profileFile(
                            stagedFile,
                            mappingPlan == null
                                    ? Collections.emptyMap()
                                    : mappingPlan.getParserSettings(),
                            mappingPlan);

            SampledFileBundle bundle = new SampledFileBundle();
            bundle.setStagedFilePath(stagedFile.getAbsolutePath());
            bundle.setFileName(stagedFile.getName());
            String cleanDomain =
                    (request.getDomain() != null && request.getDomain().contains(","))
                            ? request.getDomain().split(",")[0].trim()
                            : (request.getDomain() != null
                                    ? request.getDomain().trim()
                                    : "SURVEILLANCE");
            bundle.setDomain(cleanDomain.toUpperCase(Locale.ROOT));
            bundle.setFileProfile(profile);
            bundle.setSourcePlan(profile.getSourcePlan());
            bundle.setMultiFileZip(profile.isMultiFileZip());
            bundle.setFileList(profile.getFileList());
            bundle.setHeadersByFile(
                    profile.getHeadersByFile() != null
                            ? profile.getHeadersByFile()
                            : Collections.emptyMap());

            List<String> headerNames =
                    profile.getColumns().stream().map(ColumnProfileDto::getName).toList();
            bundle.setHeaders(headerNames);
            bundle.setSampleRows(profile.getSampleRows());

            IngestionSampleResponse response =
                    mapperService.inspectAndAutoMap(bundle, request.getTemplateId());
            response.setFileProfile(profile);
            response.setStagedFileId(stagedFileId(response.getStagedFilePath()));
            if (!response.isNeedsUserGuidance()
                    && response.getMappingPlan() != null
                    && response.getMappingPlan().getValidation() != null
                    && response.getMappingPlan().getValidation().isPassed()) {
                response.setMappingApprovalId(
                        mappingApprovalService.issue(
                                response.getStagedFilePath(),
                                response.getDomain(),
                                response.getMappingPlan()));
            }
            previewFeedbackService.review(response);
            return ResponseEntity.ok(response);
        } catch (com.aide.ingestion.service.ClinicalArchivePlanner.LayoutReviewException review) {
            return sourceLayoutReview(
                    review, new File(request.getStagedFilePath()), request.getDomain());
        } catch (Exception ex) {
            log.error("Failed to profile and auto-map dataset", ex);
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Profile and mapping error: " + ex.getMessage()));
        }
    }

    /**
     * Accepts file upload, stages it, inspects structure, matches approved template or invokes
     * Spring AI Ollama agent, and returns live canonical preview!
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/sample", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> sampleAndAutoMap(
            @RequestPart("file") MultipartFile file,
            @RequestParam("domain") String domain,
            @RequestParam(value = "templateId", required = false) String templateId,
            HttpServletRequest request) {

        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Uploaded file is empty"));
        }

        String rawOriginalName =
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "dataset.csv";
        String originalName = java.nio.file.Path.of(rawOriginalName).getFileName().toString();
        log.info(
                "Received sample request for domain={} templateId={} file={}",
                domain,
                templateId,
                originalName);

        File stagedFile = null;
        try {
            com.aide.ingestion.service.IngestionInputContract.validate(domain, originalName);
            File stagingDir = new File(uploadDir, "staging");
            if (!stagingDir.exists()) stagingDir.mkdirs();

            String stagedName = UUID.randomUUID().toString() + "_" + originalName;
            stagedFile = new File(stagingDir, stagedName);

            try (InputStream is = file.getInputStream();
                    OutputStream os = new FileOutputStream(stagedFile)) {
                is.transferTo(os);
            }

            MappingPlanDto mappingPlan = mappingPlanForTemplate(templateId);
            FileProfileDto profile =
                    fileProfiler.profileFile(
                            stagedFile,
                            mappingPlan == null
                                    ? Collections.emptyMap()
                                    : mappingPlan.getParserSettings(),
                            mappingPlan);

            SampledFileBundle bundle = new SampledFileBundle();
            bundle.setStagedFilePath(stagedFile.getAbsolutePath());
            bundle.setFileName(stagedFile.getName());
            String cleanDomain =
                    (domain != null && domain.contains(","))
                            ? domain.split(",")[0].trim()
                            : (domain != null ? domain.trim() : "SURVEILLANCE");
            bundle.setDomain(cleanDomain.toUpperCase(Locale.ROOT));
            bundle.setFileProfile(profile);
            bundle.setSourcePlan(profile.getSourcePlan());
            bundle.setMultiFileZip(profile.isMultiFileZip());
            bundle.setFileList(profile.getFileList());
            bundle.setHeadersByFile(
                    profile.getHeadersByFile() != null
                            ? profile.getHeadersByFile()
                            : Collections.emptyMap());

            List<String> headerNames =
                    profile.getColumns().stream().map(ColumnProfileDto::getName).toList();
            bundle.setHeaders(headerNames);
            bundle.setSampleRows(profile.getSampleRows());

            IngestionSampleResponse response = mapperService.inspectAndAutoMap(bundle, templateId);
            response.setFileProfile(profile);
            response.setStagedFileId(stagedFileId(response.getStagedFilePath()));
            if (!response.isNeedsUserGuidance()
                    && response.getMappingPlan() != null
                    && response.getMappingPlan().getValidation() != null
                    && response.getMappingPlan().getValidation().isPassed()) {
                response.setMappingApprovalId(
                        mappingApprovalService.issue(
                                response.getStagedFilePath(),
                                response.getDomain(),
                                response.getMappingPlan()));
            }
            previewFeedbackService.review(response);
            return ResponseEntity.ok(response);

        } catch (com.aide.ingestion.service.ClinicalArchivePlanner.LayoutReviewException review) {
            return sourceLayoutReview(review, stagedFile, domain);
        } catch (Exception ex) {
            log.error("Failed to inspect and auto-map dataset", ex);
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Auto-mapping error: " + ex.getMessage()));
        }
    }

    private ResponseEntity<?> sourceLayoutReview(
            com.aide.ingestion.service.ClinicalArchivePlanner.LayoutReviewException review,
            File source,
            String domain) {
        try {
            MappingPlanDto plan =
                    review.getPlan() == null ? MappingPlanDto.builder().build() : review.getPlan();
            plan.setSourceFingerprint(
                    schemaFingerprintService.fingerprint(source, plan.getParserSettings()));
            plan.setValidation(
                    com.aide.ingestion.dto.MappingValidationDto.builder()
                            .passed(false)
                            .summary(review.getMessage())
                            .build());
            IngestionSampleResponse response =
                    IngestionSampleResponse.builder()
                            .stagedFilePath(source.getAbsolutePath())
                            .stagedFileId(stagedFileId(source.getAbsolutePath()))
                            .fileName(source.getName())
                            .domain(domain)
                            .mappingPlan(plan)
                            .transformerScript(plan.getTransformerScript())
                            .needsUserGuidance(true)
                            .diagnosticAlert(review.getMessage())
                            .build();
            previewFeedbackService.review(response);
            return ResponseEntity.ok(response);
        } catch (Exception invalidSource) {
            return ResponseEntity.badRequest()
                    .body(
                            Map.of(
                                    "message",
                                    "Clinical source could not be read: "
                                            + invalidSource.getMessage()));
        }
    }

    /** Refines the reviewed mapping and returns an updated canonical preview. */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/refine")
    public ResponseEntity<?> refineMapping(@RequestBody RefineMappingRequest request) {
        log.info("Refine mapping request received for domain={}", request.getDomain());
        try {
            java.nio.file.Path stagingRoot =
                    java.nio.file.Path.of(uploadDir, "staging").toAbsolutePath().normalize();
            java.nio.file.Path stagedPath =
                    java.nio.file.Path.of(request.getStagedFilePath()).toAbsolutePath().normalize();
            if (!stagedPath.startsWith(stagingRoot)
                    || !java.nio.file.Files.isRegularFile(stagedPath)) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "Invalid or missing staged source file"));
            }
            MappingPlanDto plan = request.getMappingPlan();
            if (plan == null)
                return ResponseEntity.badRequest()
                        .body(
                                Map.of(
                                        "message",
                                        "The reviewed mapping plan is required for refinement"));
            File stagedFile = stagedPath.toFile();
            com.aide.ingestion.service.IngestionInputContract.validate(
                    request.getDomain(), stagedFile.getName());
            if ("CLINICAL".equalsIgnoreCase(request.getDomain())) {
                MappingPlanDto layout =
                        clinicalArchivePlanner.plan(
                                stagedFile,
                                plan.getParserSettings(),
                                plan,
                                request.getUserInstruction());
                layout.setTransformerScript(plan.getTransformerScript());
                layout.setSourceFingerprint(plan.getSourceFingerprint());
                plan = layout;
                request.setMappingPlan(plan);
            }
            FileProfileDto profile =
                    fileProfiler.profileFile(stagedFile, plan.getParserSettings(), plan);
            String sourceFingerprint =
                    schemaFingerprintService.fingerprint(stagedFile, plan.getParserSettings());
            if (!sourceFingerprint.equals(plan.getSourceFingerprint())) {
                return ResponseEntity.badRequest()
                        .body(
                                Map.of(
                                        "message",
                                        "The source schema changed; inspect it again before"
                                                + " refining the mapping"));
            }
            request.setHeaders(
                    profile.getColumns().stream().map(ColumnProfileDto::getName).toList());
            request.setSampleRows(profile.getSampleRows());
            request.setFileList(profile.getFileList());
            request.setMultiFileZip(profile.isMultiFileZip());
            request.setFileProfile(profile);
            IngestionSampleResponse response = mapperService.refineMapping(request);
            if (!response.isNeedsUserGuidance()
                    && response.getMappingPlan().getValidation().isPassed()) {
                response.setMappingApprovalId(
                        mappingApprovalService.issue(
                                response.getStagedFilePath(),
                                response.getDomain(),
                                response.getMappingPlan()));
            }
            previewFeedbackService.review(response);
            return ResponseEntity.ok(response);
        } catch (com.aide.ingestion.service.ClinicalArchivePlanner.LayoutReviewException review) {
            return sourceLayoutReview(
                    review, new File(request.getStagedFilePath()), request.getDomain());
        } catch (Exception ex) {
            log.warn(
                    "Refinement failed for domain={}",
                    request == null ? null : request.getDomain(),
                    ex);
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Refinement error: " + ex.getMessage()));
        }
    }

    /** Submits the approved template and starts the background streaming ingestion runner. */
    private String serializeMappingPlan(MappingPlanDto plan) {
        try {
            return objectMapper.writeValueAsString(plan);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Mapping plan cannot be serialized", ex);
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/jobs/start")
    public ResponseEntity<?> startIngestion(
            @RequestBody SubmitIngestionRequest request, HttpServletRequest httpRequest) {

        String jobId = UUID.randomUUID().toString();
        String traceId = httpRequest.getHeader("X-Trace-ID");
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString();
        }

        String userEmail = httpRequest.getHeader("X-User-Email");
        String userId = httpRequest.getHeader("X-User-ID");
        String userRole = httpRequest.getHeader("X-User-Role");

        String user = (userEmail != null && !userEmail.isBlank()) ? userEmail : userId;
        request.setUploadedBy(user != null ? user : "admin");
        request.setUserId(userId != null && !userId.isBlank() ? userId : "1");
        request.setUserEmail(
                userEmail != null && !userEmail.isBlank() ? userEmail : "admin@amr.dev");
        request.setUserRole(userRole != null && !userRole.isBlank() ? userRole : "ADMIN");

        if (request.getStagedFilePath() == null || request.getStagedFilePath().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(
                            JobSubmissionResponse.builder()
                                    .jobId(jobId)
                                    .status("FAILED")
                                    .message("stagedFilePath is required")
                                    .build());
        }

        java.nio.file.Path stagingPath =
                java.nio.file.Path.of(uploadDir, "staging").toAbsolutePath().normalize();
        java.nio.file.Path requestedPath =
                java.nio.file.Path.of(request.getStagedFilePath()).toAbsolutePath().normalize();

        if (!requestedPath.startsWith(stagingPath) || !java.nio.file.Files.exists(requestedPath)) {
            return ResponseEntity.badRequest()
                    .body(
                            JobSubmissionResponse.builder()
                                    .jobId(jobId)
                                    .status("FAILED")
                                    .message(
                                            "Invalid stagedFilePath: file must reside in staging"
                                                    + " directory")
                                    .build());
        }

        try {
            com.aide.ingestion.service.IngestionInputContract.validate(
                    request.getDomain(), requestedPath.getFileName().toString());
            MappingPlanDto plan = request.getMappingPlan();
            String currentSchemaFingerprint =
                    schemaFingerprintService.fingerprint(
                            requestedPath.toFile(),
                            plan == null ? Collections.emptyMap() : plan.getParserSettings());
            mappingApprovalService.verify(
                    request.getMappingApprovalId(),
                    request.getStagedFilePath(),
                    request.getDomain(),
                    currentSchemaFingerprint,
                    plan);
        } catch (Exception exception) {
            return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
        }

        log.info(
                "Submitting ingestion job {} for domain={} file={}",
                jobId,
                request.getDomain(),
                request.getFileName());

        com.aide.ingestion.entity.UploadType uploadType =
                com.aide.ingestion.entity.UploadType.SURVEILLANCE;
        if (request.getDomain() != null) {
            try {
                uploadType =
                        com.aide.ingestion.entity.UploadType.valueOf(
                                request.getDomain().toUpperCase(Locale.ROOT).trim());
            } catch (Exception ignored) {
            }
        }
        dataUploadService.createJob(
                UUID.fromString(jobId),
                request.getFileName(),
                uploadType,
                request.getStagedFilePath(),
                request.getUploadedBy());
        try {
            dataUploadService.saveSubmissionRequest(
                    UUID.fromString(jobId),
                    new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(request));
        } catch (Exception ex) {
            log.error("Could not persist restartable ingestion request job={}", jobId, ex);
            return ResponseEntity.internalServerError()
                    .body(
                            JobSubmissionResponse.builder()
                                    .jobId(jobId)
                                    .status("FAILED")
                                    .message("Could not persist ingestion request")
                                    .build());
        }

        if (Boolean.TRUE.equals(request.getSaveAsTemplate())
                && (request.getMappingPlan() != null
                        || (request.getTransformerScript() != null
                                && !request.getTransformerScript().isBlank()))) {
            try {
                String tplName =
                        (request.getTemplateName() != null && !request.getTemplateName().isBlank())
                                ? request.getTemplateName().trim()
                                : (request.getFileName() != null
                                        ? "Template for " + request.getFileName()
                                        : "Custom Template");
                String tplId =
                        "TPL_"
                                + UUID.randomUUID()
                                        .toString()
                                        .substring(0, 8)
                                        .toUpperCase(Locale.ROOT);
                com.aide.ingestion.entity.IngestionTemplate newTemplate =
                        com.aide.ingestion.entity.IngestionTemplate.builder()
                                .templateId(tplId)
                                .domain(
                                        request.getDomain() != null
                                                ? request.getDomain().toUpperCase(Locale.ROOT)
                                                : "SURVEILLANCE")
                                .displayName(tplName)
                                .description(
                                        "Saved from ingestion upload of "
                                                + (request.getFileName() != null
                                                        ? request.getFileName()
                                                        : "dataset"))
                                .fingerprint(
                                        request.getMappingPlan() != null
                                                        && request.getMappingPlan()
                                                                        .getSourceFingerprint()
                                                                != null
                                                ? request.getMappingPlan().getSourceFingerprint()
                                                : "FP_" + tplId)
                                .transformerCode(
                                        request.getMappingPlan() != null
                                                ? request.getMappingPlan().getTransformerScript()
                                                : request.getTransformerScript())
                                .mappingPlan(
                                        request.getMappingPlan() == null
                                                ? null
                                                : serializeMappingPlan(request.getMappingPlan()))
                                .isApproved(true)
                                .updatedAt(java.time.LocalDateTime.now())
                                .build();
                templateRepository.save(newTemplate);
                log.info(
                        "Persisted custom template id={} name={} from job={}",
                        tplId,
                        tplName,
                        jobId);
            } catch (Exception ex) {
                log.warn(
                        "Failed to auto-save template from ingestion job {}: {}",
                        jobId,
                        ex.getMessage());
            }
        }

        if (request.getTemplateId() != null && !request.getTemplateId().isBlank()) {
            templateRepository.incrementUsage(request.getTemplateId());
        }
        streamingRunner.runIngestionAsync(jobId, request, traceId);

        return ResponseEntity.ok(
                JobSubmissionResponse.builder()
                        .jobId(jobId)
                        .status("QUEUED")
                        .message("Ingestion job started successfully")
                        .build());
    }
}
