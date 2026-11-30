package com.processing.query.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.processing.query.dto.QueryRequest;
import com.processing.query.entity.ConversationEntity;
import com.processing.query.entity.TurnEntity;
import com.processing.query.model.QueryDomain;
import com.processing.query.repository.ConversationRepository;
import com.processing.query.repository.TurnRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QueryConversationServiceTest {
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final TurnRepository turns = mock(TurnRepository.class);
    private final QueryConversationService service = new QueryConversationService(conversations, turns, new ObjectMapper());

    @Test
    void rejectsForeignConversationBeforeReadingTurns() {
        UUID id = UUID.randomUUID();
        var error = assertThrows(ResponseStatusException.class, () -> service.previousSql(request(id), "17"));
        assertEquals(403, error.getStatusCode().value());
        verifyNoInteractions(turns);
    }

    @Test
    void rejectsConversationWithoutUserIdentity() {
        var error = assertThrows(ResponseStatusException.class, () -> service.previousSql(request(UUID.randomUUID()), null));
        assertEquals(401, error.getStatusCode().value());
        verifyNoInteractions(conversations, turns);
    }

    @Test
    void refusesToMixConversationDomains() {
        UUID id = UUID.randomUUID();
        when(conversations.findByIdAndUserId(id, 17L)).thenReturn(Optional.of(
                ConversationEntity.builder().id(id).userId(17L).domain("CLINICAL").build()));
        assertThrows(IllegalArgumentException.class, () -> service.previousSql(request(id), "17"));
        verifyNoInteractions(turns);
    }

    @Test
    void usesLastOwnedTurnForFollowup() {
        UUID id = UUID.randomUUID();
        when(conversations.findByIdAndUserId(id, 17L)).thenReturn(Optional.of(
                ConversationEntity.builder().id(id).userId(17L).domain("SURVEILLANCE").build()));
        when(turns.findByConversationIdOrderByTurnIndexAsc(id)).thenReturn(List.of(
                TurnEntity.builder().generatedSql("SELECT 1").question("What is E. coli?").build(),
                TurnEntity.builder().generatedSql("SELECT 2").question("Show resistance in India").build()));
        assertEquals("SELECT 2", service.previousSql(request(id), "17"));
        assertEquals("Show resistance in India", service.previousQuestion(request(id), "17"));
    }

    private QueryRequest request(UUID id) {
        QueryRequest request = new QueryRequest();
        request.setDomain(QueryDomain.SURVEILLANCE);
        request.setConversationId(id.toString());
        return request;
    }
}
