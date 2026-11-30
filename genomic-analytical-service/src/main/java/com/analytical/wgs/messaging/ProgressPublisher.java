/**
 * Publishes WGS job progress events back to the job management service.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.wgs.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProgressPublisher {

    private final RabbitTemplate rabbitTemplate;

    /** Publishes a progress update, propagating the current trace ID. */
    public void publishProgress(JobProgressMessage message) {
        message.setTraceId(MDC.get("traceId"));
        String routingKey = RabbitMQConfig.JOB_PROGRESS_ROUTING_KEY_PREFIX + message.getJobId();
        rabbitTemplate.convertAndSend(RabbitMQConfig.JOB_PROGRESS_EXCHANGE, routingKey, message);
        log.debug("Published WGS progress job={} completion={}%", message.getJobId(), message.getCompletion());
    }
}
