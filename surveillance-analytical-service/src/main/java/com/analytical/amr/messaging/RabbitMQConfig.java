package com.analytical.amr.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {
    public static final String EXCHANGE = "ingestion.batch";
    public static final String OUTCOMES = "ingestion.batch.outcomes";
    public static final String DEAD = "ingestion.batch.dead";
    @Bean public TopicExchange batchExchange() { return new TopicExchange(EXCHANGE, true, false); }
    @Bean public TopicExchange deadExchange() { return new TopicExchange(DEAD, true, false); }
    @Bean public Jackson2JsonMessageConverter messageConverter(ObjectMapper mapper) { return new Jackson2JsonMessageConverter(mapper); }
    @Bean public RabbitTemplate rabbitTemplate(ConnectionFactory connection, Jackson2JsonMessageConverter converter) {
        RabbitTemplate template = new RabbitTemplate(connection);
        template.setMessageConverter(converter); template.setMandatory(true); return template;
    }
    @Bean(name="manualAckRabbitListenerContainerFactory")
    public SimpleRabbitListenerContainerFactory manualAckRabbitListenerContainerFactory(ConnectionFactory connection,
            Jackson2JsonMessageConverter converter) {
        var factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connection); factory.setMessageConverter(converter);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL); factory.setPrefetchCount(1);
        factory.setDefaultRequeueRejected(false); return factory;
    }
    @Bean public Queue outcomeQueue() {
        return QueueBuilder.durable(OUTCOMES).quorum().withArgument("x-delivery-limit", 5).withArgument("x-dead-letter-strategy", "at-least-once").withArgument("x-overflow", "reject-publish")
                .deadLetterExchange(DEAD).deadLetterRoutingKey(OUTCOMES).build();
    }
    @Bean public Binding outcomeBinding() { return BindingBuilder.bind(outcomeQueue()).to(batchExchange()).with(OUTCOMES); }
    @Bean public Queue outcomeDeadQueue() { return QueueBuilder.durable(OUTCOMES + ".dead").quorum().build(); }
    @Bean public Binding outcomeDeadBinding() { return BindingBuilder.bind(outcomeDeadQueue()).to(deadExchange()).with(OUTCOMES); }
    @Value("${ingestion.domain:SURVEILLANCE}") private String domain;
    @Bean public Queue batchQueue() {
        return QueueBuilder.durable("ingestion.batch." + domain.toLowerCase(java.util.Locale.ROOT)).quorum()
                .withArgument("x-delivery-limit", 5).withArgument("x-dead-letter-strategy", "at-least-once").withArgument("x-overflow", "reject-publish").deadLetterExchange(DEAD)
                .deadLetterRoutingKey("ingestion.batch." + domain.toLowerCase(java.util.Locale.ROOT)).build();
    }
    @Bean public Binding batchBinding() { return BindingBuilder.bind(batchQueue()).to(batchExchange()).with(batchQueue().getName()); }
    @Bean public Queue batchDeadQueue() { return QueueBuilder.durable(batchQueue().getName() + ".dead").quorum().build(); }
    @Bean public Binding batchDeadBinding() { return BindingBuilder.bind(batchDeadQueue()).to(deadExchange()).with(batchQueue().getName()); }

}
