package com.analytical.amr.taxonomy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class TaxonomyStore {
    private record Payload(List<Map<String, String>> drugs, List<Map<String, String>> pathogens) {}
    private final ObjectMapper mapper;
    private final long initialWaitSeconds;
    private final CompletableFuture<TaxonomySnapshot> initial = new CompletableFuture<>();
    private volatile TaxonomySnapshot current;

    public TaxonomyStore(ObjectMapper mapper,
            @Value("${taxonomy.initial-wait-seconds:30}") long initialWaitSeconds) {
        if (initialWaitSeconds < 1) throw new IllegalArgumentException("Taxonomy wait must be positive");
        this.mapper = mapper;
        this.initialWaitSeconds = initialWaitSeconds;
    }

    @RabbitListener(queues = "${taxonomy.snapshot-queue}", containerFactory = "manualAckRabbitListenerContainerFactory")
    public void receive(Message message, Channel channel) throws Exception {
        Payload payload = mapper.readValue(message.getBody(), Payload.class);
        if (payload.drugs() == null || payload.pathogens() == null)
            throw new IllegalArgumentException("Taxonomy snapshot must include both dictionaries");
        var next = new TaxonomySnapshot(payload.drugs(), payload.pathogens());
        current = next;
        initial.complete(next);
        channel.basicAck(message.getMessageProperties().getDeliveryTag(), false);
        log.debug("Applied shared taxonomy snapshot");
    }

    public TaxonomySnapshot snapshot() {
        TaxonomySnapshot ready = current;
        if (ready != null) return ready;
        try {
            return initial.get(initialWaitSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Taxonomy wait interrupted", exception);
        } catch (Exception exception) {
            throw new IllegalStateException("Shared taxonomy is unavailable; ingestion must publish its reference data", exception);
        }
    }
}
