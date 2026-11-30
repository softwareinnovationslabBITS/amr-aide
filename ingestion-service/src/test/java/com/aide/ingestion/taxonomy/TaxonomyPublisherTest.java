package com.aide.ingestion.taxonomy;

import com.aide.ingestion.entity.TaxonomyDrugMapping;
import com.aide.ingestion.service.TaxonomyReferenceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TaxonomyPublisherTest {
    @Test
    void publishesPersistentDatabaseSnapshotAndRecoversAfterBrokerFailure() throws Exception {
        var references = mock(TaxonomyReferenceService.class);
        var rabbit = mock(RabbitTemplate.class);
        var mapper = new ObjectMapper();
        when(references.getAllDrugs()).thenReturn(List.of(TaxonomyDrugMapping.builder()
                .aliasName("brand").canonicalName("Drug A").drugClass("Edited class").awareCategory("Access").build()));
        when(references.getAllPathogens()).thenReturn(List.of());
        doAnswer(call -> {
            Message message = call.getArgument(2);
            assertEquals(MessageDeliveryMode.PERSISTENT, message.getMessageProperties().getDeliveryMode());
            var payload = mapper.readTree(message.getBody());
            assertEquals("Edited class", payload.path("drugs").get(0).path("drugClass").asText());
            assertTrue(payload.path("pathogens").isArray());
            CorrelationData correlation = call.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(eq("test.taxonomy"), eq(""), any(Message.class), any(CorrelationData.class));
        var publisher = new TaxonomyPublisher(references, mapper, rabbit, "test.taxonomy", 1);
        publisher.publish();
        verify(rabbit).send(eq("test.taxonomy"), eq(""), any(Message.class), any(CorrelationData.class));
        reset(rabbit);
        doThrow(new org.springframework.amqp.AmqpException("Unavailable"))
                .when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        assertDoesNotThrow(publisher::publish);
        verify(references, times(2)).getAllDrugs();
    }
}
