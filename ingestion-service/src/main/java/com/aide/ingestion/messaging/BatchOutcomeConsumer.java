package com.aide.ingestion.messaging;

import com.aide.ingestion.config.RabbitMQConfig;
import com.aide.ingestion.service.BatchDeliveryLedgerService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BatchOutcomeConsumer {
    private final ObjectMapper mapper;
    private final BatchDeliveryLedgerService ledger;
    @RabbitListener(queues=RabbitMQConfig.OUTCOMES, containerFactory="manualAckRabbitListenerContainerFactory")
    public void consume(Message message, Channel channel) throws Exception {
        long tag = message.getMessageProperties().getDeliveryTag();
        try {
            var event = mapper.readTree(message.getBody());
            String job = event.path("jobId").asText(), batch = event.path("batchId").asText();
            var delivery = ledger.load(job, batch);
            if (delivery == null) throw new IllegalArgumentException("Outcome has no registered delivery");
            if ("COMMITTED".equals(event.path("status").asText())) {
                for (String field : new String[]{"inserted", "duplicates", "rejected"})
                    if (!event.path(field).isIntegralNumber() || !event.path(field).canConvertToInt() || event.path(field).asInt() < 0)
                        throw new IllegalArgumentException("Invalid batch counts");
                int inserted = event.get("inserted").asInt(), duplicates = event.get("duplicates").asInt(), rejected = event.get("rejected").asInt();
                if ((long)inserted + duplicates + rejected != delivery.publishedRows())
                    throw new IllegalArgumentException("Outcome does not account for the complete batch");
                ledger.committed(job, delivery, inserted, duplicates, rejected);
            } else if ("FAILED".equals(event.path("status").asText())) {
                ledger.failed(job, delivery, event.path("error").asText("Analytical consumer failed"));
            } else throw new IllegalArgumentException("Invalid batch outcome status");
            channel.basicAck(tag, false);
        } catch (IllegalArgumentException invalid) {
            channel.basicReject(tag, false);
        } catch (Exception unavailable) {
            channel.basicNack(tag, false, true);
        }
    }
}
