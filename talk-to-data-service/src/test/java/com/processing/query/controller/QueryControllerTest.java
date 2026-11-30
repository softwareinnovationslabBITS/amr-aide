package com.processing.query.controller;

import com.processing.query.repository.ConversationRepository;
import com.processing.query.repository.TurnRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class QueryControllerTest {

    private final QueryController healthController = new QueryController(null, null, null, null, null, null, null);

    @Test
    void healthReturnsServiceStatusMessage() {
        ResponseEntity<Map<String, String>> response = healthController.health();
        assertEquals(200, response.getStatusCode().value());
        assertEquals("Talk to Data Service is running", response.getBody().get("status"));
    }

    @Test
    void conversationReadRequiresNumericUserIdentity() {
        ConversationRepository conversations = mock(ConversationRepository.class);
        QueryController controller = controller(conversations, mock(TurnRepository.class));
        assertEquals(401, controller.getConversationTurns(UUID.randomUUID().toString(), "service-user").getStatusCode().value());
        verifyNoInteractions(conversations);
    }

    @Test
    void conversationDeleteCannotFallThroughToUnscopedDelete() {
        ConversationRepository conversations = mock(ConversationRepository.class);
        TurnRepository turns = mock(TurnRepository.class);
        QueryController controller = controller(conversations, turns);
        assertEquals(401, controller.deleteConversation(UUID.randomUUID().toString(), null).getStatusCode().value());
        verifyNoInteractions(conversations, turns);
    }

    @Test
    void conversationDeleteRequiresOwnership() {
        ConversationRepository conversations = mock(ConversationRepository.class);
        TurnRepository turns = mock(TurnRepository.class);
        QueryController controller = controller(conversations, turns);
        UUID id = UUID.randomUUID();
        assertEquals(403, controller.deleteConversation(id.toString(), "17").getStatusCode().value());
        verify(conversations).findByIdAndUserId(id, 17L);
        verifyNoInteractions(turns);
    }

    @Test
    void helpfulFeedbackDoesNotClaimIndexingWithoutSchema() {
        var metadata = mock(com.processing.query.service.MetadataCache.class);
        var vector = mock(com.processing.query.service.VectorDbService.class);
        QueryController controller = new QueryController(null, metadata, null, vector, null, null, null);
        ResponseEntity<?> response = controller.recordFeedback(Map.of(
                "helpful", true, "question", "Count records", "sql", "SELECT count(*) FROM isolate",
                "domain", "SURVEILLANCE"), "17");
        assertEquals(false, ((Map<?, ?>) response.getBody()).get("exemplarIndexed"));
        verifyNoInteractions(vector);
    }

    private QueryController controller(ConversationRepository conversations, TurnRepository turns) {
        return new QueryController(null, null, null, null, null, conversations, turns);
    }
}
