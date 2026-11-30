package com.aide.ingestion.service;

import com.aide.ingestion.dto.DataUploadJobDto;
import com.aide.ingestion.dto.JobProgressMessage;
import com.aide.ingestion.entity.DataUploadJob;
import com.aide.ingestion.entity.UploadStatus;
import com.aide.ingestion.entity.UploadType;
import com.aide.ingestion.repository.DataUploadJobRepository;
import com.aide.ingestion.sse.JobProgressSseRegistry;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataUploadService {

    private final DataUploadJobRepository repository;
    private final JobProgressSseRegistry sseRegistry;
    private final RedisTemplate<String, Object> redisTemplate;

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.beans.factory.annotation.Qualifier("lifecycleRestTemplate")
    private RestTemplate lifecycleRestTemplate;

    private final IngestionMetricsService ingestionMetrics;

    @Value("${surveillance.service.url}")
    private String surveillanceUrl;

    @Value("${clinical.service.url}")
    private String clinicalUrl;

    /** Lists all data upload jobs ordered by most recent first. */
    public List<DataUploadJobDto> getAllJobs() {
        return repository.findAllByOrderByUploadDateDesc().stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /** Opens an SSE stream for real-time progress of a specific upload job. */
    public Optional<SseEmitter> openProgressStream(UUID jobId) {
        return repository
                .findById(jobId)
                .map(job -> sseRegistry.subscribe(job.getId().toString(), toProgressMessage(job)));
    }

    /** Creates and persists a new DataUploadJob record. */
    public DataUploadJob createJob(
            UUID jobId, String fileName, UploadType type, String filePath, String user) {
        DataUploadJob job =
                DataUploadJob.builder()
                        .id(jobId)
                        .type(type)
                        .status(UploadStatus.Running)
                        .fileName(fileName)
                        .fileType(type.name())
                        .filePath(filePath != null ? filePath : "")
                        .columnMapping("{}")
                        .parserConfig("{}")
                        .processedRows(0)
                        .failedRows(0)
                        .totalRows(0)
                        .completion(0.0)
                        .isActive(false)
                        .uploadUser(user != null ? user : "admin")
                        .uploadDate(LocalDateTime.now())
                        .updatedUser(user != null ? user : "admin")
                        .updatedDate(LocalDateTime.now())
                        .build();

        job = repository.save(job);
        broadcastJobSnapshot(job);
        log.info(
                "Created and registered data upload job {} for file={} type={}",
                jobId,
                fileName,
                type);
        return job;
    }

    public void saveSubmissionRequest(UUID jobId, String requestJson) {
        repository
                .findById(jobId)
                .ifPresent(
                        job -> {
                            job.setParserConfig(requestJson);
                            job.setUpdatedDate(LocalDateTime.now());
                            repository.save(job);
                        });
    }

    /** Requests pause and returns only after the worker confirms a flushed row boundary. */
    public Optional<DataUploadJobDto> pauseJob(UUID jobId, String requestedBy) {
        return repository
                .findById(jobId)
                .map(
                        job -> {
                            if (job.getStatus() == UploadStatus.Paused) return toDto(job);
                            if (job.getStatus() != UploadStatus.Running
                                    && job.getStatus() != UploadStatus.Queued
                                    && job.getStatus() != UploadStatus.Unzipping) return toDto(job);
                            redisTemplate
                                    .opsForValue()
                                    .set("job:" + jobId + ":control", "PAUSE", 7, TimeUnit.DAYS);
                            long deadline =
                                    System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(30);
                            while (System.currentTimeMillis() < deadline) {
                                DataUploadJob current = repository.findById(jobId).orElse(job);
                                if (current.getStatus() == UploadStatus.Paused
                                        || current.getStatus() == UploadStatus.Processed
                                        || current.getStatus() == UploadStatus.PartiallyProcessed
                                        || current.getStatus() == UploadStatus.Failed
                                        || current.getStatus() == UploadStatus.Cancelled
                                        || current.getStatus() == UploadStatus.Deleted) {
                                    broadcastJobSnapshot(current);
                                    if (current.getStatus() == UploadStatus.Paused)
                                        ingestionMetrics.recordLifecycle("pause", "confirmed");
                                    return toDto(current);
                                }
                                try {
                                    Thread.sleep(100);
                                } catch (InterruptedException ex) {
                                    Thread.currentThread().interrupt();
                                    throw new IllegalStateException(
                                            "Interrupted while waiting for ingestion pause"
                                                + " acknowledgement");
                                }
                            }
                            ingestionMetrics.recordLifecycle("pause", "timeout");
                            throw new IllegalStateException(
                                    "Worker did not confirm pause within 30 seconds; job remains "
                                            + repository
                                                    .findById(jobId)
                                                    .map(j -> j.getStatus().name())
                                                    .orElse("unknown"));
                        });
    }

    /** Resumes a paused upload job. */
    public Optional<DataUploadJobDto> resumeJob(UUID jobId, String requestedBy) {
        return repository
                .findById(jobId)
                .map(
                        job -> {
                            if (job.getStatus() != UploadStatus.Paused) {
                                return toDto(job);
                            }

                            LocalDateTime now = LocalDateTime.now();
                            int updated =
                                    repository.transitionStatusIfCurrent(
                                            job.getId(),
                                            UploadStatus.Paused,
                                            UploadStatus.Running,
                                            requestedBy,
                                            now);

                            if (updated > 0) {
                                // Clear pause control in Redis
                                String controlKey = "job:" + jobId + ":control";
                                redisTemplate.delete(controlKey);

                                DataUploadJob runningJob = repository.findById(jobId).orElse(job);
                                broadcastJobSnapshot(runningJob);
                                log.info(
                                        "Job {} resumed (cleared control in Redis, DB set to"
                                            + " Running) by {}",
                                        jobId,
                                        requestedBy);
                                ingestionMetrics.recordLifecycle("resume", "confirmed");
                                return toDto(runningJob);
                            }

                            return repository.findById(jobId).map(this::toDto).orElse(toDto(job));
                        });
    }

    /** Requests cancellation and waits for the worker to resolve its current batch. */
    public Optional<DataUploadJobDto> cancelJob(UUID jobId, String requestedBy) {
        return repository
                .findById(jobId)
                .map(
                        job -> {
                            if (job.getStatus() == UploadStatus.Cancelled
                                    || job.getStatus() == UploadStatus.Processed
                                    || job.getStatus() == UploadStatus.Deleted
                                    || job.getStatus() == UploadStatus.Failed
                                    || job.getStatus() == UploadStatus.PartiallyProcessed)
                                return toDto(job);
                            redisTemplate
                                    .opsForValue()
                                    .set("job:" + jobId + ":control", "CANCEL", 7, TimeUnit.DAYS);
                            long deadline =
                                    System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(30);
                            while (System.currentTimeMillis() < deadline) {
                                DataUploadJob current = repository.findById(jobId).orElse(job);
                                if (current.getStatus() == UploadStatus.Cancelled
                                        || current.getStatus() == UploadStatus.Processed
                                        || current.getStatus() == UploadStatus.Failed
                                        || current.getStatus() == UploadStatus.PartiallyProcessed) {
                                    broadcastJobSnapshot(current);
                                    if (current.getStatus() == UploadStatus.Cancelled)
                                        ingestionMetrics.recordLifecycle("cancel", "confirmed");
                                    return toDto(current);
                                }
                                try {
                                    Thread.sleep(100);
                                } catch (InterruptedException ex) {
                                    Thread.currentThread().interrupt();
                                    throw new IllegalStateException(
                                            "Interrupted while waiting for ingestion cancellation"
                                                + " acknowledgement");
                                }
                            }
                            ingestionMetrics.recordLifecycle("cancel", "timeout");
                            throw new IllegalStateException(
                                    "Worker did not confirm cancellation within 30 seconds; job is"
                                        + " still resolving");
                        });
    }

    /**
     * Soft-deletes a finished dataset only after downstream visibility and cache changes are
     * confirmed.
     */
    public Optional<DataUploadJobDto> deleteCompletedJob(UUID jobId, String requestedBy) {
        return repository
                .findById(jobId)
                .map(
                        job -> {
                            UploadStatus currentStatus = job.getStatus();
                            if (currentStatus == UploadStatus.Deleted) return toDto(job);
                            if (currentStatus != UploadStatus.Processed
                                    && currentStatus != UploadStatus.Cancelled
                                    && currentStatus != UploadStatus.Failed
                                    && currentStatus != UploadStatus.PartiallyProcessed)
                                return toDto(job);

                            if (!propagateDeletion(job, requestedBy)) {
                                ingestionMetrics.recordLifecycle("delete", "failed");
                                throw new IllegalStateException(
                                        "Downstream soft deletion and cache invalidation were not"
                                            + " confirmed; job state was not changed");
                            }

                            LocalDateTime now = LocalDateTime.now();
                            int updated =
                                    repository.transitionStatusAndActiveIfCurrent(
                                            job.getId(),
                                            currentStatus,
                                            UploadStatus.Deleted,
                                            false,
                                            requestedBy,
                                            now);
                            if (updated == 0) {
                                DataUploadJob latest = repository.findById(jobId).orElse(job);
                                if (latest.getStatus() != UploadStatus.Deleted) {
                                    throw new IllegalStateException(
                                            "Dataset was hidden downstream but its audited job"
                                                + " state could not be updated");
                                }
                                return toDto(latest);
                            }

                            DataUploadJob deletedJob = repository.findById(jobId).orElse(job);
                            broadcastJobSnapshot(deletedJob);
                            log.info(
                                    "Dataset soft-deleted job={} actor={} status={} active={}",
                                    jobId,
                                    requestedBy,
                                    deletedJob.getStatus(),
                                    deletedJob.getIsActive());
                            ingestionMetrics.recordLifecycle("delete", "confirmed");
                            return toDto(deletedJob);
                        });
    }

    private boolean propagateDeletion(DataUploadJob job, String requestedBy) {
        String base =
                switch (job.getType()) {
                    case SURVEILLANCE -> surveillanceUrl;
                    case CLINICAL -> clinicalUrl;
                    default -> throw new IllegalStateException(
                            "Soft deletion is not supported for domain " + job.getType());
                };
        String path =
                job.getType() == UploadType.CLINICAL
                        ? "/api/clinical/datasets/"
                        : "/api/surveillance/datasets/";
        String url = base + path + job.getId() + "/deletion";
        HttpHeaders headers = new HttpHeaders();
        headers.set(
                "X-User-ID",
                requestedBy == null || requestedBy.isBlank() ? "ingestion-service" : requestedBy);
        headers.set("X-User-Role", "ADMIN");
        headers.set("X-User-Email", job.getUploadUser());
        try {
            ResponseEntity<java.util.Map> response =
                    lifecycleRestTemplate.exchange(
                            url, HttpMethod.PUT, new HttpEntity<>(headers), java.util.Map.class);
            return response.getStatusCode().is2xxSuccessful()
                    && response.getBody() != null
                    && Boolean.TRUE.equals(response.getBody().get("deleted"))
                    && Boolean.FALSE.equals(response.getBody().get("active"));
        } catch (HttpStatusCodeException ex) {
            log.error(
                    "Downstream soft deletion failed job={} status={} body={}",
                    job.getId(),
                    ex.getStatusCode(),
                    ex.getResponseBodyAsString());
            return false;
        } catch (Exception ex) {
            log.error("Downstream soft deletion failed job={}: {}", job.getId(), ex.getMessage());
            return false;
        }
    }

    /** Toggles activation flag on a finished upload job. */
    public Optional<DataUploadJobDto> toggleJobActivation(
            UUID jobId, boolean activate, String requestedBy) {
        return repository
                .findById(jobId)
                .map(
                        job -> {
                            if (job.getStatus() == UploadStatus.Deleted) {
                                throw new IllegalStateException(
                                        "Cannot change activation for deleted job");
                            }
                            if (activate
                                    && job.getStatus() != UploadStatus.Processed
                                    && job.getStatus() != UploadStatus.PartiallyProcessed) {
                                throw new IllegalStateException(
                                        "Only completed or partially processed datasets can be"
                                            + " activated");
                            }
                            if (Boolean.valueOf(activate).equals(job.getIsActive())) {
                                return toDto(job);
                            }

                            if (!propagateAvailability(job, activate)) {
                                throw new IllegalStateException(
                                        "Downstream dataset visibility change was not confirmed;"
                                            + " job state was not changed");
                            }

                            LocalDateTime now = LocalDateTime.now();
                            int updated =
                                    repository.updateActiveIfCurrent(
                                            job.getId(),
                                            job.getStatus(),
                                            Boolean.TRUE.equals(job.getIsActive()),
                                            activate,
                                            requestedBy,
                                            now);

                            if (updated > 0) {
                                DataUploadJob updatedJob = repository.findById(jobId).orElse(job);
                                log.info(
                                        "Job {} {} by {}",
                                        jobId,
                                        activate ? "activated" : "deactivated",
                                        requestedBy);
                                ingestionMetrics.recordLifecycle(
                                        activate ? "activate" : "deactivate", "confirmed");
                                return toDto(updatedJob);
                            }

                            return repository.findById(jobId).map(this::toDto).orElse(toDto(job));
                        });
    }

    private boolean propagateAvailability(DataUploadJob job, boolean active) {
        String base =
                switch (job.getType()) {
                    case SURVEILLANCE -> surveillanceUrl;
                    case CLINICAL -> clinicalUrl;
                    default -> throw new IllegalStateException(
                            "Activation is not supported for domain " + job.getType());
                };
        String url =
                base
                        + (job.getType() == UploadType.CLINICAL
                                ? "/api/clinical/datasets/"
                                : "/api/surveillance/datasets/")
                        + job.getId()
                        + "/activation?active="
                        + active;
        HttpHeaders headers = new HttpHeaders();
        headers.set(
                "X-User-ID",
                job.getUpdatedUser() != null ? job.getUpdatedUser() : job.getUploadUser());
        headers.set("X-User-Role", "ADMIN");
        headers.set("X-User-Email", job.getUploadUser());
        try {
            ResponseEntity<java.util.Map> response =
                    lifecycleRestTemplate.exchange(
                            url, HttpMethod.PUT, new HttpEntity<>(headers), java.util.Map.class);
            return response.getStatusCode().is2xxSuccessful()
                    && response.getBody() != null
                    && Boolean.valueOf(active).equals(response.getBody().get("active"));
        } catch (HttpStatusCodeException ex) {
            log.error(
                    "Downstream availability propagation failed job={} active={} status={} body={}",
                    job.getId(),
                    active,
                    ex.getStatusCode(),
                    ex.getResponseBodyAsString());
            return false;
        } catch (Exception ex) {
            log.error(
                    "Downstream availability propagation failed job={} active={}: {}",
                    job.getId(),
                    active,
                    ex.getMessage());
            return false;
        }
    }

    public void broadcastJobSnapshot(DataUploadJob job) {
        sseRegistry.publish(toProgressMessage(job));
    }

    public JobProgressMessage toProgressMessage(DataUploadJob job) {
        return JobProgressMessage.builder()
                .jobId(job.getId().toString())
                .status(job.getStatus().name())
                .processedRows(job.getProcessedRows())
                .mappedRows(job.getMappedRows())
                .failedRows(job.getFailedRows())
                .discardedRows(job.getDiscardedRows())
                .totalRows(job.getTotalRows())
                .completion(job.getCompletion())
                .build();
    }

    public DataUploadJobDto toDto(DataUploadJob job) {
        return DataUploadJobDto.builder()
                .id(job.getId())
                .type(job.getType())
                .status(job.getStatus())
                .fileName(job.getFileName())
                .fileType(job.getFileType())
                .uploadUser(job.getUploadUser())
                .uploadDate(job.getUploadDate())
                .uploadedDate(job.getUploadDate())
                .processedRows(job.getProcessedRows())
                .mappedRows(job.getMappedRows())
                .failedRows(job.getFailedRows())
                .discardedRows(job.getDiscardedRows())
                .rejectedRows(job.getRejectedRows())
                .publishedRows(job.getPublishedRows())
                .insertedRows(job.getInsertedRows())
                .duplicateRows(job.getDuplicateRows())
                .deliveryFailedRows(job.getDeliveryFailedRows())
                .totalRows(job.getTotalRows())
                .completion(job.getCompletion())
                .isActive(Boolean.TRUE.equals(job.getIsActive()))
                .updatedUser(job.getUpdatedUser())
                .updatedDate(job.getUpdatedDate())
                .lastUpdatedDate(job.getUpdatedDate())
                .build();
    }
}
