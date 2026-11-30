package com.aide.ingestion.service;

import com.aide.ingestion.dto.JobProgressMessage;
import com.aide.ingestion.entity.UploadStatus;
import com.aide.ingestion.repository.DataUploadJobRepository;
import com.aide.ingestion.sse.JobProgressSseRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class JobProgressService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final ChannelTopic jobProgressTopic;
    private final DataUploadJobRepository jobRepository;
    private final JobProgressSseRegistry sseRegistry;

    public void updateProgress(String jobId, String status, int processedRows, int failedRows, int totalRows, String traceId) {
        updateProgress(jobId, status, processedRows, failedRows, 0, totalRows, traceId);
    }

    public void updateProgress(String jobId, String status, int processedRows, int failedRows, int discardedRows, int totalRows, String traceId) {
        updateProgress(jobId, status, processedRows, failedRows, discardedRows, getSavedMappedRows(jobId),
                getSavedRejectedRows(jobId), totalRows, traceId);
    }

    public void updateProgress(String jobId, String status, int processedRows, int failedRows, int discardedRows,
                              int mappedRows, int rejectedRows, int totalRows, String traceId) {
        double rawCompletion = totalRows > 0 ? (double) processedRows / totalRows * 100.0 : 0.0;
        final double completion = Math.min(100.0, Math.max(0.0, rawCompletion));

        // 1. Update Redis Checkpoint
        String skipRowsKey = "job:" + jobId + ":skipRows";
        String statusKey = "job:" + jobId + ":status";
        redisTemplate.opsForValue().set(skipRowsKey, String.valueOf(processedRows), 7, TimeUnit.DAYS);
        redisTemplate.opsForValue().set(statusKey, status, 7, TimeUnit.DAYS);

        // 2. Build Progress Message
        JobProgressMessage msg = JobProgressMessage.builder()
                .jobId(jobId)
                .status(status)
                .processedRows(processedRows)
                .mappedRows(mappedRows)
                .failedRows(failedRows)
                .rejectedRows(rejectedRows)
                .discardedRows(discardedRows)
                .totalRows(totalRows)
                .completion(completion)
                .traceId(traceId != null ? traceId : UUID.randomUUID().toString())
                .build();

        // Redis pub/sub broadcasts to SSE subscribers attached to every ingestion replica.
        try {
            stringRedisTemplate.convertAndSend(jobProgressTopic.getTopic(), objectMapper.writeValueAsString(msg));
        } catch (Exception exception) {
            log.warn("Cross-replica progress publish failed job={}: {}", jobId, exception.getMessage());
            sseRegistry.publish(msg);
        }

        // 4. Update Database Record
        try {
            UUID jobUuid = UUID.fromString(jobId);
            jobRepository.findById(jobUuid).ifPresent(job -> {
                UploadStatus nextStatus = parseUploadStatus(status);
                job.setStatus(nextStatus);
                job.setProcessedRows(Math.max(job.getProcessedRows() != null ? job.getProcessedRows() : 0, processedRows));
                job.setFailedRows(Math.max(job.getFailedRows() != null ? job.getFailedRows() : 0, failedRows));
                job.setDiscardedRows(Math.max(job.getDiscardedRows() != null ? job.getDiscardedRows() : 0, discardedRows));
                job.setMappedRows(Math.max(job.getMappedRows() != null ? job.getMappedRows() : 0, mappedRows));
                if (totalRows > 0) {
                    job.setTotalRows(Math.max(job.getTotalRows() != null ? job.getTotalRows() : 0, totalRows));
                }
                job.setCompletion(completion);
                job.setUpdatedDate(LocalDateTime.now());
                if (nextStatus == UploadStatus.Failed || nextStatus == UploadStatus.Cancelled || nextStatus == UploadStatus.PartiallyProcessed) {
                    job.setIsActive(false);
                } else if (nextStatus == UploadStatus.Processed) {
                    job.setIsActive(true);
                }
                jobRepository.save(job);
                double elapsedSeconds =
                        Math.max(0.001, Duration.between(job.getUploadDate(), job.getUpdatedDate()).toMillis() / 1000.0);
                log.info(
                        "Ingestion progress job={} traceId={} domain={} status={} elapsedSeconds={}"
                                + " sourceRowsProcessed={} insertedPrimaryRecords={} recordsPerSecond={}"
                                + " mappedRows={} publishedRows={} mappingFailures={} discardedRows={}"
                                + " duplicateRows={} rejectedRows={} deliveryFailures={}",
                        jobId, msg.getTraceId(), job.getType(), nextStatus, elapsedSeconds,
                        job.getProcessedRows(), job.getInsertedRows(), job.getInsertedRows() / elapsedSeconds,
                        job.getMappedRows(), job.getPublishedRows(), job.getFailedRows(), job.getDiscardedRows(),
                        job.getDuplicateRows(), job.getRejectedRows(), job.getDeliveryFailedRows());
            });
        } catch (Exception ex) {
            log.debug("Database update error for jobId={}: {}", jobId, ex.getMessage());
        }
    }


    public int getSavedMappedRows(String jobId) {
        return savedCounter(jobId, DataUploadJobCounter.MAPPED);
    }

    public int getSavedFailedRows(String jobId) {
        return savedCounter(jobId, DataUploadJobCounter.FAILED);
    }

    public int getSavedDiscardedRows(String jobId) {
        return savedCounter(jobId, DataUploadJobCounter.DISCARDED);
    }

    public int getSavedRejectedRows(String jobId) {
        return savedCounter(jobId, DataUploadJobCounter.REJECTED);
    }

    public int getSavedDeliveryFailedRows(String jobId) {
        return savedCounter(jobId, DataUploadJobCounter.DELIVERY_FAILED);
    }

    public int getSavedCommittedRows(String jobId) {
        return savedCounter(jobId, DataUploadJobCounter.INSERTED)
                + savedCounter(jobId, DataUploadJobCounter.DUPLICATE);
    }

    private int savedCounter(String jobId, DataUploadJobCounter counter) {
        try {
            return jobRepository.findById(UUID.fromString(jobId)).map(job -> switch (counter) {
                case MAPPED -> job.getMappedRows();
                case FAILED -> job.getFailedRows();
                case DISCARDED -> job.getDiscardedRows();
                case REJECTED -> job.getRejectedRows();
                case DELIVERY_FAILED -> job.getDeliveryFailedRows();
                case INSERTED -> job.getInsertedRows();
                case DUPLICATE -> job.getDuplicateRows();
            }).orElse(0);
        } catch (Exception ignored) {
            return 0;
        }
    }

    private enum DataUploadJobCounter { MAPPED, FAILED, DISCARDED, REJECTED, DELIVERY_FAILED, INSERTED, DUPLICATE }

    public void markControlStatus(String jobId,String status) {
        var job=jobRepository.findById(UUID.fromString(jobId)).orElseThrow();
        updateProgress(jobId,status,job.getProcessedRows(),job.getFailedRows(),job.getDiscardedRows(),
                job.getMappedRows(),job.getRejectedRows(),job.getTotalRows(),null);
    }

    public String checkControl(String jobId) {
        String controlKey = "job:" + jobId + ":control";
        Object val = redisTemplate.opsForValue().get(controlKey);
        return val != null ? val.toString().toUpperCase().trim() : null;
    }

    public int getSavedCheckpoint(String jobId) {
        try {
            var durableCheckpoint = jobRepository.findById(UUID.fromString(jobId))
                    .map(job -> job.getProcessedRows() == null ? 0 : job.getProcessedRows());
            if (durableCheckpoint.isPresent()) return durableCheckpoint.get();
        } catch (Exception ignored) { }
        String skipRowsKey = "job:" + jobId + ":skipRows";
        Object val = redisTemplate.opsForValue().get(skipRowsKey);
        if (val != null) {
            try {
                return Integer.parseInt(val.toString());
            } catch (Exception ignored) { }
        }
        return 0;
    }

    private UploadStatus parseUploadStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) return UploadStatus.Running;
        for (UploadStatus s : UploadStatus.values()) {
            if (s.name().equalsIgnoreCase(rawStatus.trim())) return s;
        }
        return UploadStatus.Running;
    }
}
