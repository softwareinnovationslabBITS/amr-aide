package com.processing.query.controller;

import com.processing.query.dto.MetadataStatus;
import com.processing.query.dto.QueryRequest;
import com.processing.query.dto.QueryResponse;
import com.processing.query.model.QueryDomain;
import com.processing.query.service.MetadataCache;
import com.processing.query.service.QueryProcessingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.processing.query.dto.VectorDocumentDTO;
import com.processing.query.service.LlmClient;
import com.processing.query.service.SqlValidator;
import com.processing.query.service.VectorDbService;

import com.processing.query.repository.ConversationRepository;
import com.processing.query.repository.TurnRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/query")
@RequiredArgsConstructor
@Slf4j
public class QueryController {

    private final QueryProcessingService queryProcessingService;
    private final MetadataCache metadataCache;
    private final LlmClient llmClient;
    private final VectorDbService vectorDbService;
    private final SqlValidator sqlValidator;


    private final ConversationRepository conversationRepository;
    private final TurnRepository turnRepository;

    /** Returns a health-check response for the Talk to Data Service. */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "Talk to Data Service is running"));
    }

    /** Executes a natural language query for the requested domain with optional user tracking. */
    @PostMapping("/execute")
    public ResponseEntity<?> execute(
            @RequestBody QueryRequest request,
            @RequestHeader(value = "X-User-ID", required = false) String userId) {
        try {
            QueryResponse response = queryProcessingService.execute(request, userId);
            return ResponseEntity.ok(response);
        } catch (org.springframework.web.server.ResponseStatusException exc) {
            return ResponseEntity.status(exc.getStatusCode())
                    .body(Map.of("error", exc.getReason() == null ? "Query access denied" : exc.getReason()));
        } catch (IllegalArgumentException exc) {
            log.warn("Query rejected: {}", exc.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", exc.getMessage()));
        } catch (IllegalStateException exc) {
            log.warn("Query processing unavailable: {}", exc.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", exc.getMessage()));
        } catch (Exception exc) {
            log.error("Query execution failed", exc);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Query execution failed"));
        }
    }

    private Long resolveUserId(String headerUserId) {
        if (headerUserId != null && !headerUserId.isBlank()) {
            try {
                return Long.parseLong(headerUserId.trim());
            } catch (NumberFormatException ignored) {}
        }
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
            try {
                return Long.parseLong(auth.getName().trim());
            } catch (NumberFormatException ignored) {}
        }
        return null;
    }

    /** Lists recent conversation threads for the authenticated user. */
    @GetMapping("/conversations")
    public ResponseEntity<?> listConversations(
            @RequestHeader(value = "X-User-ID", required = false) String userId) {
        Long uid = resolveUserId(userId);
        if (uid == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "A valid user identity is required"));
        }
        try {
            return ResponseEntity.ok(conversationRepository.findByUserIdOrderByUpdatedAtDesc(uid));
        } catch (Exception e) {
            log.warn("Failed to list conversations for user {}: {}", uid, e.getMessage());
            return ResponseEntity.ok(List.of());
        }
    }

    /** Returns all turns within a specific conversation session. */
    @GetMapping("/conversations/{id}")
    public ResponseEntity<?> getConversationTurns(
            @PathVariable("id") String id,
            @RequestHeader(value = "X-User-ID", required = false) String userId) {
        try {
            UUID convId = UUID.fromString(id);
            Long uid = resolveUserId(userId);
            if (uid == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "A valid user identity is required"));
            }
            if (conversationRepository.findByIdAndUserId(convId, uid).isEmpty()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Access denied to conversation"));
            }
            return ResponseEntity.ok(turnRepository.findByConversationIdOrderByTurnIndexAsc(convId));
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    /** Deletes a conversation session and all its turns. */
    @DeleteMapping("/conversations/{id}")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<?> deleteConversation(
            @PathVariable("id") String id,
            @RequestHeader(value = "X-User-ID", required = false) String userId) {
        try {
            UUID convId = UUID.fromString(id);
            Long uid = resolveUserId(userId);
            if (uid == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "A valid user identity is required"));
            }
            var conversation = conversationRepository.findByIdAndUserId(convId, uid).orElse(null);
            if (conversation == null) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Access denied to conversation"));
            }
            turnRepository.deleteByConversationId(convId);
            conversationRepository.delete(conversation);
            return ResponseEntity.ok(Map.of("status", "Conversation deleted"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Deletes all conversation sessions and turns for the requesting user. */
    @DeleteMapping("/conversations")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<?> deleteAllConversations(
            @RequestHeader(value = "X-User-ID", required = false) String userId) {
        try {
            Long uid = resolveUserId(userId);
            if (uid == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "A valid user identity is required"));
            }
            var userConvs = conversationRepository.findByUserIdOrderByUpdatedAtDesc(uid);
            for (var c : userConvs) {
                turnRepository.deleteByConversationId(c.getId());
                conversationRepository.delete(c);
            }
            log.info("Cleared all conversations userId={} count={}", uid, userConvs.size());
            return ResponseEntity.ok(Map.of("status", "Conversations cleared", "count", userConvs.size()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Admin endpoint to purge all conversations for a deleted or deactivated user. */
    @DeleteMapping("/users/{userId}/conversations")
    @PreAuthorize("hasRole('ADMIN')")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<?> purgeUserConversations(
            @PathVariable("userId") Long targetUserId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        try {
            var userConvs = conversationRepository.findByUserIdOrderByUpdatedAtDesc(targetUserId);
            for (var c : userConvs) {
                turnRepository.deleteByConversationId(c.getId());
                conversationRepository.delete(c);
            }
            return ResponseEntity.ok(Map.of("status", "Purged conversations for user " + targetUserId, "count", userConvs.size()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Records user feedback (thumbs up/down) on a query turn. If approved, indexes as verified exemplar in vector DB. */
    @PostMapping("/feedback")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> recordFeedback(
            @RequestBody Map<String, Object> payload,
            @RequestHeader(value = "X-User-ID", required = false) String userId) {
        try {
            boolean helpful = Boolean.TRUE.equals(payload.get("helpful"));
            String question = (String) payload.get("question");
            String sql = (String) payload.get("sql");
            String domain = (String) payload.get("domain");

            log.info("Received query feedback userId={} helpful={} domain={}", userId, helpful, domain);

            boolean indexed = false;
            if (helpful && question != null && sql != null && domain != null) {
                try {
                    QueryDomain qDomain = QueryDomain.valueOf(domain.toUpperCase(Locale.ROOT));
                    var schemaOpt = metadataCache.get(qDomain);
                    if (schemaOpt.isPresent()) {
                        sqlValidator.validate(sql, schemaOpt.get(), 500);
                        vectorDbService.ingestExemplar(payload);
                        indexed = true;
                        log.info("Validated and indexed approved exemplar into Qdrant collection 'ttd_verified_exemplars'");
                    }
                } catch (Exception ve) {
                    log.warn("Vector indexing of approved exemplar skipped due to validation failure: {}", ve.getMessage());
                }
            }
            return ResponseEntity.ok(Map.of("status", "Feedback recorded", "exemplarIndexed", indexed));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Refreshes schema metadata for Surveillance/Clinical. */
    @PostMapping("/metadata/refresh")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> refreshMetadata(
            @RequestParam(name = "includeExtras", defaultValue = "false") boolean includeExtras) {
        queryProcessingService.refreshMetadata(includeExtras);
        return ResponseEntity.ok(Map.of("status", "metadata refresh triggered"));
    }

    /** Returns the cached metadata status for each domain. */
    @GetMapping("/metadata/status")
    public ResponseEntity<List<MetadataStatus>> metadataStatus() {
        List<MetadataStatus> statusList = Arrays.stream(QueryDomain.values())
                .map(domain -> MetadataStatus.builder()
                        .domain(domain)
                        .available(metadataCache.get(domain).isPresent())
                        .lastUpdated(metadataCache.getLastUpdated(domain).orElse(null))
                        .error(metadataCache.getError(domain).orElse(null))
                        .build())
                .collect(Collectors.toList());
        return ResponseEntity.ok(statusList);
    }

    /** Ingests mapping or concept text into vector database with mandatory title and text. */
    @PostMapping("/admin/vector/ingest")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> ingestVector(
            @RequestParam(name = "collection", defaultValue = "medical_info") String collection,
            @RequestBody Map<String, String> payload) {
        String title = payload.get("title");
        String text = payload.get("text");
        if (title == null || title.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Title is required"));
        }
        if (text == null || text.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Text definition is required"));
        }
        try {
            vectorDbService.ingest(collection.trim(), title.trim(), text.trim());
            return ResponseEntity.ok(Map.of("status", "Ingested successfully"));
        } catch (Exception e) {
            log.error("Failed to ingest text into vector DB", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /** Retrieves all uploaded documents in the vector collection. */
    @GetMapping("/admin/vector/documents")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<VectorDocumentDTO>> listDocuments(
            @RequestParam(name = "collection", defaultValue = "medical_info") String collection,
            @RequestParam(name = "limit", defaultValue = "200") int limit) {
        try {
            List<VectorDocumentDTO> docs = vectorDbService.listDocuments(collection.trim(), limit);
            return ResponseEntity.ok(docs);
        } catch (Exception e) {
            log.error("Failed to list vector documents", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(List.of());
        }
    }

    /** Deletes a specific document from the vector collection. */
    @DeleteMapping("/admin/vector/documents/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> deleteDocument(
            @PathVariable("id") String id,
            @RequestParam(name = "collection", defaultValue = "medical_info") String collection) {
        try {
            vectorDbService.deleteDocument(collection.trim(), id);
            return ResponseEntity.ok(Map.of("status", "Document deleted successfully"));
        } catch (Exception e) {
            log.error("Failed to delete vector document", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /** Executes similarity test search across vector collection returning top K matches with scores. */
    @PostMapping("/admin/vector/search")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> searchVector(
            @RequestParam(name = "collection", defaultValue = "medical_info") String collection,
            @RequestParam(name = "topK", defaultValue = "5") int topK,
            @RequestBody Map<String, String> payload) {
        String query = payload.get("query");
        if (query == null || query.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Query parameter is required"));
        }
        try {
            List<Float> embedding = llmClient.embed(query.trim());
            if (embedding == null || embedding.isEmpty()) {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(Map.of("error", "Failed to generate query embedding"));
            }
            List<VectorDocumentDTO> matches = vectorDbService.searchDocuments(collection.trim(), embedding, topK);
            return ResponseEntity.ok(matches);
        } catch (Exception e) {
            log.error("Failed to search vector DB", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /** Clears specific collection or all vector collections. */
    @DeleteMapping("/admin/vector/clear")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> clearVector(
            @RequestParam(name = "collection", required = false) String collection) {
        try {
            if (collection != null && !collection.isBlank()) {
                vectorDbService.clearCollection(collection.trim());
                return ResponseEntity.ok(Map.of("status", "Collection '" + collection.trim() + "' cleared successfully"));
            } else {
                vectorDbService.clearAllCollections();
                return ResponseEntity.ok(Map.of("status", "All vector collections cleared successfully"));
            }
        } catch (Exception e) {
            log.error("Failed to clear vector collection(s)", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }
}
