package com.analytical.ehr.taxonomy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TaxonomyStoreTest {
    @Test
    void replacesDeletedMappingsAndAcknowledgesOnlyValidSnapshots() throws Exception {
        var store = new TaxonomyStore(new ObjectMapper(), 1);
        var channel = mock(Channel.class);
        var first = MessageBuilder.withBody(("{\"drugs\":[{\"aliasName\":\"brand\",\"canonicalName\":\"Drug A\","
                + "\"drugClass\":\"Class A\",\"awareCategory\":\"Access\"}],\"pathogens\":[]}")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8)).setDeliveryTag(1L).build();
        store.receive(first, channel);
        var initial = store.snapshot();
        assertEquals("Drug A", initial.drug("brand").name());
        verify(channel).basicAck(1L, false);
        var second = MessageBuilder.withBody("{\"drugs\":[],\"pathogens\":[]}".getBytes())
                .setDeliveryTag(2L).build();
        store.receive(second, channel);
        assertEquals("Unknown", store.snapshot().drug("brand").drugClass());
        assertEquals("Drug A", initial.drug("brand").name());
        verify(channel).basicAck(2L, false);
        var invalid = MessageBuilder.withBody("{\"drugs\":[]}".getBytes()).setDeliveryTag(3L).build();
        assertThrows(IllegalArgumentException.class, () -> store.receive(invalid, channel));
        verify(channel, never()).basicAck(3L, false);
        assertEquals("Unknown", store.snapshot().drug("brand").drugClass());
    }

    @Test
    void failsExplicitlyWithoutAnInitialSnapshot() {
        var store = new TaxonomyStore(new ObjectMapper(), 1);
        assertThrows(IllegalStateException.class, store::snapshot);
    }
}
