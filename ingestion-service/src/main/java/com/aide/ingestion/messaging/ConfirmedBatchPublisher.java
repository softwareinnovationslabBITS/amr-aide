package com.aide.ingestion.messaging;

import com.aide.ingestion.config.RabbitMQConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class ConfirmedBatchPublisher {
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    @Value("${ingestion.delivery.publish-timeout-seconds:15}") private int publishTimeout;
    public void publish(String domain, String jobId, String batchId, List<Map<String,Object>> records) throws Exception {
        if (domain == null || !domain.matches("[A-Za-z][A-Za-z0-9_]{1,31}")) throw new IllegalArgumentException("Invalid analytical domain");
        Map<String,Object> envelope = Map.of("jobId", jobId, "batchId", batchId, "records", records);
        Message message = MessageBuilder.withBody(mapper.writeValueAsBytes(envelope))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON).setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setMessageId(jobId + ":" + batchId).build();
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        rabbit.send(RabbitMQConfig.EXCHANGE, "ingestion.batch." + domain.toLowerCase(Locale.ROOT), message, correlation);
        var confirmed = correlation.getFuture().get(publishTimeout, TimeUnit.SECONDS);
        if (!confirmed.isAck() || correlation.getReturned() != null)
            throw new IllegalStateException("Broker did not route and confirm the batch");
    }
}
