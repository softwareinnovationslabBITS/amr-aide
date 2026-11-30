package com.processing.query.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.processing.query.dto.ContextInfoDTO;
import com.processing.query.dto.QueryExecutionResponse;
import com.processing.query.dto.QueryRequest;
import com.processing.query.entity.ConversationEntity;
import com.processing.query.entity.TurnEntity;
import com.processing.query.repository.ConversationRepository;
import com.processing.query.repository.TurnRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class QueryConversationService {
    private final ConversationRepository conversations;
    private final TurnRepository turns;
    private final ObjectMapper objectMapper;

    public String previousSql(QueryRequest request, String identity) {
        if (request.getConversationId() == null || request.getConversationId().isBlank()) return null;
        UUID id = conversationId(request.getConversationId());
        Long userId = userId(identity);
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid user identity is required");
        var conversation = conversations.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied to conversation"));
        if (!request.getDomain().name().equals(conversation.getDomain())) {
            throw new IllegalArgumentException("Conversation domain does not match query domain");
        }
        var history = turns.findByConversationIdOrderByTurnIndexAsc(id);
        return history.isEmpty() ? null : history.get(history.size() - 1).getGeneratedSql();
    }

    public String previousQuestion(QueryRequest request, String identity) {
        if (request.getConversationId() == null || request.getConversationId().isBlank()) return null;
        UUID id = conversationId(request.getConversationId());
        Long userId = userId(identity);
        if (userId == null) return null;
        var conversationOpt = conversations.findByIdAndUserId(id, userId);
        if (conversationOpt.isEmpty()) return null;
        var history = turns.findByConversationIdOrderByTurnIndexAsc(id);
        return history.isEmpty() ? null : history.get(history.size() - 1).getQuestion();
    }

    public String saveTurn(QueryRequest request, String identity, String sql, String summary,
            QueryExecutionResponse response, ContextInfoDTO context) {
        Long userId = userId(identity);
        if (userId == null) return null;
        String originalId = request.getConversationId();
        try {
            ConversationEntity conversation;
            if (originalId == null || originalId.isBlank()) {
                String question = request.getQuestion();
                conversation = ConversationEntity.builder().id(UUID.randomUUID()).userId(userId)
                        .title(question.length() > 60 ? question.substring(0, 57) + "..." : question)
                        .domain(request.getDomain().name()).build();
            } else {
                conversation = conversations.findByIdAndUserId(conversationId(originalId), userId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied to conversation"));
                conversation.setUpdatedAt(Instant.now());
            }
            conversations.save(conversation);
            var history = turns.findByConversationIdOrderByTurnIndexAsc(conversation.getId());
            turns.save(TurnEntity.builder().id(UUID.randomUUID()).conversationId(conversation.getId())
                    .turnIndex(history.size() + 1).question(request.getQuestion()).generatedSql(sql).summary(summary)
                    .resultColumns(objectMapper.writeValueAsString(response.getColumns()))
                    .resultRows(objectMapper.writeValueAsString(response.getRows()))
                    .contextInfo(objectMapper.writeValueAsString(context))
                    .elapsedMs((int) response.getElapsedMs()).build());
            return conversation.getId().toString();
        } catch (ResponseStatusException error) {
            throw error;
        } catch (Exception error) {
            log.warn("Conversation persistence failed userId={} conversationId={} error={}", userId, originalId, error.getMessage());
            return originalId;
        }
    }

    private UUID conversationId(String value) {
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Invalid conversation ID");
        }
    }

    private Long userId(String identity) {
        String value = identity;
        if (value == null || value.isBlank()) {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            value = authentication == null ? null : authentication.getName();
        }
        if (value == null || value.isBlank() || "anonymousUser".equals(value)) return null;
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException error) {
            log.debug("Non-numeric query identity rejected");
            return null;
        }
    }
}
