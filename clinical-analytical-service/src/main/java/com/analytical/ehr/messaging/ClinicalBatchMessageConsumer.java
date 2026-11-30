package com.analytical.ehr.messaging;

import com.fasterxml.jackson.databind.*;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class ClinicalBatchMessageConsumer {
    private final CommittedBatchService persistence;
    private final ObjectMapper mapper;
    private final RabbitTemplate rabbit;
    @Value("${ingestion.domain:CLINICAL}") private String domain;
    @RabbitListener(queues="#{batchQueue.name}", containerFactory="manualAckRabbitListenerContainerFactory")
    public void consumeBatch(Message message, Channel channel) throws Exception {
        long tag = message.getMessageProperties().getDeliveryTag();
        JsonNode envelope = null;
        try {
            if (message.getBody().length > 16 * 1024 * 1024) throw new IllegalArgumentException("Batch exceeds message limit");
            envelope = mapper.readTree(message.getBody());
            publish(persistence.persist(envelope));
            channel.basicAck(tag, false);
        } catch (Exception exception) {
            Number deliveries = (Number)message.getMessageProperties().getHeaders().getOrDefault("x-delivery-count", 0L);
            boolean permanent = exception instanceof IllegalArgumentException || deliveries.longValue() >= 4;
            String jobId = envelope != null && envelope.path("jobId").isTextual()
                    ? envelope.path("jobId").asText() : "unavailable";
            log.warn("Clinical batch delivery failed job={} attempt={} errorType={}",
                    jobId, deliveries.longValue() + 1, exception.getClass().getSimpleName());
            if (permanent && envelope != null && envelope.path("jobId").isTextual() && envelope.path("batchId").isTextual()) {
                try {
                    publish(Map.of("jobId", envelope.get("jobId").asText(), "batchId", envelope.get("batchId").asText(),
                            "status", "FAILED", "error", "Analytical batch could not be committed; inspect its dead-letter record"));
                    channel.basicReject(tag, false);
                } catch (Exception unavailable) { channel.basicNack(tag, false, true); }
            } else if (permanent) channel.basicReject(tag, false);
            else { Thread.sleep(250L * (deliveries.longValue() + 1)); channel.basicNack(tag, false, true); }
        }
    }
    private void publish(Map<String,Object> event) throws Exception {
        Message message = MessageBuilder.withBody(mapper.writeValueAsBytes(event))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON).setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        rabbit.send(RabbitMQConfig.EXCHANGE, RabbitMQConfig.OUTCOMES, message, correlation);
        if (!correlation.getFuture().get(15, TimeUnit.SECONDS).isAck() || correlation.getReturned() != null)
            throw new IllegalStateException("Analytical outcome was not durably routed");
    }
}
