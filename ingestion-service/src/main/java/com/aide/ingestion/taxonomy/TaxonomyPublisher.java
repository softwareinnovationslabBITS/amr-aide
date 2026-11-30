package com.aide.ingestion.taxonomy;

import com.aide.ingestion.service.TaxonomyReferenceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@Slf4j
public class TaxonomyPublisher {
    private record DrugRow(String aliasName, String canonicalName, String drugClass, String awareCategory) {}
    private record PathogenRow(String aliasSpecies, String canonicalSpecies, String genus, String family) {}
    private final TaxonomyReferenceService references;
    private final ObjectMapper mapper;
    private final RabbitTemplate rabbit;
    private final String exchange;
    private final long confirmTimeoutSeconds;

    public TaxonomyPublisher(TaxonomyReferenceService references, ObjectMapper mapper, RabbitTemplate rabbit,
            @Value("${taxonomy.exchange}") String exchange,
            @Value("${taxonomy.confirm-timeout-seconds:5}") long confirmTimeoutSeconds) {
        this.references = references;
        this.mapper = mapper;
        this.rabbit = rabbit;
        this.exchange = exchange;
        this.confirmTimeoutSeconds = confirmTimeoutSeconds;
    }

    @EventListener(TaxonomyChanged.class)
    public void changed() { publish(); }

    @Scheduled(fixedDelayString = "${taxonomy.publish-interval-ms:10000}", initialDelayString = "${taxonomy.publish-interval-ms:10000}")
    public synchronized void publish() {
        try {
            var drugs = references.getAllDrugs().stream().map(row -> new DrugRow(
                    row.getAliasName(), row.getCanonicalName(), row.getDrugClass(), row.getAwareCategory())).toList();
            var pathogens = references.getAllPathogens().stream().map(row -> new PathogenRow(
                    row.getAliasSpecies(), row.getCanonicalSpecies(), row.getGenus(), row.getFamily())).toList();
            var payload = Map.of("drugs", drugs, "pathogens", pathogens);
            var message = MessageBuilder.withBody(mapper.writeValueAsBytes(payload))
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
            var correlation = new CorrelationData(UUID.randomUUID().toString());
            rabbit.send(exchange, "", message, correlation);
            if (!correlation.getFuture().get(confirmTimeoutSeconds, TimeUnit.SECONDS).isAck()
                    || correlation.getReturned() != null)
                throw new IllegalStateException("Taxonomy snapshot was not durably routed");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("Taxonomy publication interrupted");
        } catch (Exception exception) {
            log.warn("Taxonomy publication failed; the next scheduled snapshot will retry: {}", exception.getClass().getSimpleName());
        }
    }
}
