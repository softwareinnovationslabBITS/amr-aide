package com.aide.ingestion.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.aide.ingestion.dto.SubmitIngestionRequest;
import com.aide.ingestion.entity.DataUploadJob;
import com.aide.ingestion.entity.UploadStatus;
import com.aide.ingestion.repository.DataUploadJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class IngestionJobRecovery {
    private final DataUploadJobRepository jobs;
    private final StreamingIngestionRunner runner;
    private final ObjectMapper objectMapper;
    private final RedisTemplate<String, Object> redisTemplate;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedDelayString = "${ingestion.worker.recovery-scan-ms:15000}",
            initialDelayString = "${ingestion.worker.recovery-scan-ms:15000}")
    public void recoverInterruptedJobs() {
        for (DataUploadJob job : jobs.findAllByStatusIn(List.of(
                UploadStatus.Running, UploadStatus.Paused, UploadStatus.Queued, UploadStatus.Unzipping))) {
            try {
                SubmitIngestionRequest request = objectMapper.readValue(job.getParserConfig(), SubmitIngestionRequest.class);
                String controlKey = "job:" + job.getId() + ":control";
                if (job.getStatus() == UploadStatus.Paused) {
                    redisTemplate.opsForValue().set(controlKey, "PAUSE", 7, TimeUnit.DAYS);
                } else {
                    Object control = redisTemplate.opsForValue().get(controlKey);
                    if ("PAUSE".equalsIgnoreCase(String.valueOf(control))
                            || "CANCEL".equalsIgnoreCase(String.valueOf(control))) {
                        redisTemplate.expire(controlKey, 7, TimeUnit.DAYS);
                    } else if (control != null) {
                        redisTemplate.delete(controlKey);
                    }
                }
                runner.runIngestionAsync(job.getId().toString(), request, UUID.randomUUID().toString());
                log.info("Dispatched recoverable ingestion job={} state={} checkpoint={}", job.getId(), job.getStatus(), job.getProcessedRows());
            } catch (Exception ex) {
                log.error("Could not recover interrupted ingestion job={}", job.getId(), ex);
            }
        }
    }
}
