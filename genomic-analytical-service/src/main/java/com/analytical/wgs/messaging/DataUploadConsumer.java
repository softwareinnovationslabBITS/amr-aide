/**
 * Consumes WGS data upload jobs from RabbitMQ and starts processing.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.wgs.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataUploadConsumer {

    private final ProgressPublisher progressPublisher;

    /** Receives a WGS upload job, restores trace context, and starts processing. */
    @RabbitListener(queues = RabbitMQConfig.WGS_DATA_QUEUE)
    public void consumeWgsDataUpload(DataUploadMessage message) {
        if (message.getTraceId() != null) {
            MDC.put("traceId", message.getTraceId());
        }
        try {
            log.info("Received WGS upload job={} file={}", message.getJobId(), message.getFileName());
            progressPublisher.publishProgress(JobProgressMessage.builder()
                    .jobId(message.getJobId())
                    .status("Running")
                    .processedRows(0)
                    .failedRows(0)
                    .totalRows(0)
                    .completion(0.0)
                    .build());
            log.info("WGS job={} processing started", message.getJobId());
        } finally {
            MDC.remove("traceId");
        }
    }
}
