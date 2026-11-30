package com.aide.ingestion.taxonomy;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TaxonomyMessagingConfig {
    @Bean
    public Declarables taxonomyTopology(
            @Value("${taxonomy.exchange}") String exchangeName,
            @Value("${taxonomy.clinical-queue}") String clinicalQueueName,
            @Value("${taxonomy.surveillance-queue}") String surveillanceQueueName) {
        var exchange = new FanoutExchange(exchangeName, true, false);
        var clinical = QueueBuilder.durable(clinicalQueueName).maxLength(1).build();
        var surveillance = QueueBuilder.durable(surveillanceQueueName).maxLength(1).build();
        return new Declarables(exchange, clinical, surveillance,
                BindingBuilder.bind(clinical).to(exchange),
                BindingBuilder.bind(surveillance).to(exchange));
    }
}
