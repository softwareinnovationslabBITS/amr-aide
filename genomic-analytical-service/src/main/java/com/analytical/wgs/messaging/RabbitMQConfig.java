/**
 * Declares RabbitMQ exchanges, queues, and bindings used by the WGS Analytical Service.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.wgs.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String DATA_UPLOAD_EXCHANGE = "data.upload.exchange";
    public static final String WGS_DATA_QUEUE = "wgs.data.upload.queue";
    public static final String WGS_UPLOAD_ROUTING_KEY = "data.upload.wgs";

    public static final String JOB_PROGRESS_EXCHANGE = "job.progress.exchange";
    public static final String JOB_PROGRESS_ROUTING_KEY_PREFIX = "job.progress.";

    /** Creates a Jackson-based JSON message converter. */
    @Bean
    public Jackson2JsonMessageConverter messageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    /** Creates a RabbitTemplate configured with JSON message conversion. */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         Jackson2JsonMessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        return template;
    }

    /** Declares the topic exchange for data upload routing. */
    @Bean
    public TopicExchange dataUploadExchange() {
        return new TopicExchange(DATA_UPLOAD_EXCHANGE, true, false);
    }

    /** Declares the durable WGS data upload queue. */
    @Bean
    public Queue wgsDataQueue() {
        return new Queue(WGS_DATA_QUEUE, true);
    }

    /** Binds the WGS queue to the data upload exchange. */
    @Bean
    public Binding wgsDataBinding() {
        return BindingBuilder.bind(wgsDataQueue()).to(dataUploadExchange()).with(WGS_UPLOAD_ROUTING_KEY);
    }

    /** Declares the topic exchange for job progress events. */
    @Bean
    public TopicExchange jobProgressExchange() {
        return new TopicExchange(JOB_PROGRESS_EXCHANGE, true, false);
    }
}
