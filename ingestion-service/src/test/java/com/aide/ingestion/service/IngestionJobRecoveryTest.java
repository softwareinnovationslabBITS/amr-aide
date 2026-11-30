package com.aide.ingestion.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.aide.ingestion.entity.DataUploadJob;
import com.aide.ingestion.entity.UploadStatus;
import com.aide.ingestion.dto.SubmitIngestionRequest;
import com.aide.ingestion.repository.DataUploadJobRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IngestionJobRecoveryTest {
    @Mock private DataUploadJobRepository jobs;
    @Mock private StreamingIngestionRunner runner;
    @Mock private RedisTemplate<String, Object> redisTemplate;
    @Mock private ValueOperations<String, Object> values;
    @Mock private ObjectMapper objectMapper;

    @InjectMocks private IngestionJobRecovery recovery;

    @Test
    void preservesCancelControlWhenRecoveringRunningJob() throws Exception {
        UUID jobId = UUID.randomUUID();
        String key = "job:" + jobId + ":control";
        DataUploadJob job = DataUploadJob.builder()
                .id(jobId)
                .status(UploadStatus.Running)
                .parserConfig("{}")
                .build();
        when(jobs.findAllByStatusIn(anyList())).thenReturn(List.of(job));
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(values.get(key)).thenReturn("CANCEL");
        when(objectMapper.readValue("{}", SubmitIngestionRequest.class)).thenReturn(new SubmitIngestionRequest());

        recovery.recoverInterruptedJobs();

        verify(redisTemplate).expire(key, 7, TimeUnit.DAYS);
        verify(redisTemplate, never()).delete(key);
        verify(runner).runIngestionAsync(eq(jobId.toString()), any(), anyString());
    }
}
