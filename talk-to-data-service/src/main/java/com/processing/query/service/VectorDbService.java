package com.processing.query.service;

import com.processing.query.dto.VectorDocumentDTO;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Service managing Qdrant vector database operations with semantic chunking and retrieval.
 *
 * @author vishrut.bhushan
 * @version 2.0
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VectorDbService {

    private final RestTemplate restTemplate;
    private final LlmClient llmClient;

    @Value("${qdrant.url}")
    private String qdrantUrl;

    /** Initializes Qdrant collections. */
    public void initCollections() {
        createCollection("medical_info");
        createCollection("ttd_verified_exemplars");
    }

    private void createCollection(String name) {
        try {
            String checkUrl = qdrantUrl + "/collections/" + name;
            try {
                restTemplate.getForEntity(checkUrl, Map.class);
                log.info("Qdrant collection '{}' already exists.", name);
                return;
            } catch (Exception e) {
                // Collection does not exist, proceed to create
            }

            String url = qdrantUrl + "/collections/" + name;
            Map<String, Object> body = new HashMap<>();
            Map<String, Object> vectors = new HashMap<>();
            vectors.put("size", 384); // MiniLM dimension
            vectors.put("distance", "Cosine");
            body.put("vectors", vectors);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            restTemplate.exchange(url, HttpMethod.PUT, entity, Map.class);
            log.info("Created Qdrant collection '{}'", name);
        } catch (Exception e) {
            log.error("Failed to initialize Qdrant collection '{}': {}", name, e.getMessage());
        }
    }

    /**
     * Ingests a document by splitting into semantic chunks, generating vector embeddings, and
     * storing all chunks with parent document references.
     *
     * @param collection Qdrant collection name.
     * @param title Mandatory concept/document title.
     * @param text Complete raw text content.
     */
    public void ingest(String collection, String title, String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Text content cannot be blank");
        }

        initCollections();

        String trimmedTitle = title != null && !title.isBlank() ? title.trim() : "Untitled Concept";
        String trimmedText = text.trim();
        String documentId = UUID.randomUUID().toString();
        String createdAt = Instant.now().toString();

        List<String> chunks = createSemanticChunks(trimmedText, 350);
        if (chunks.isEmpty()) {
            chunks = List.of(trimmedText);
        }

        List<Map<String, Object>> points = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            String chunk = chunks.get(i);
            List<Float> embedding = llmClient.embed(chunk);
            if (embedding == null || embedding.isEmpty()) {
                log.warn("Skipping chunk {} due to empty embedding", i);
                continue;
            }

            Map<String, Object> point = new HashMap<>();
            point.put("id", UUID.randomUUID().toString());
            point.put("vector", embedding);

            Map<String, Object> payload = new HashMap<>();
            payload.put("documentId", documentId);
            payload.put("title", trimmedTitle);
            payload.put("text", chunk);
            payload.put("fullDocument", trimmedText);
            payload.put("chunkIndex", i);
            payload.put("totalChunks", chunks.size());
            payload.put("createdAt", createdAt);
            point.put("payload", payload);

            points.add(point);
        }

        if (points.isEmpty()) {
            throw new RuntimeException("Failed to generate embeddings for document chunks");
        }

        try {
            String url = qdrantUrl + "/collections/" + collection + "/points?wait=true";
            Map<String, Object> body = Map.of("points", points);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            ResponseEntity<Map> response =
                    restTemplate.exchange(url, HttpMethod.PUT, entity, Map.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new RuntimeException(
                        "Qdrant point insertion returned status " + response.getStatusCode());
            }
            log.info(
                    "Successfully ingested document '{}' ({} chunks) natively into Qdrant"
                        + " collection '{}'",
                    trimmedTitle,
                    points.size(),
                    collection);
        } catch (Exception e) {
            log.error("Failed to insert points into Qdrant: {}", e.getMessage());
            throw new RuntimeException("Qdrant insertion failed: " + e.getMessage(), e);
        }
    }

    /**
     * Ingests a verified query exemplar with structured metadata (domain, question, complete SQL,
     * summary, and conversation context). Unlike generic unstructured text, exemplars are stored as
     * a single, atomic point without destructive chunking.
     */
    public void ingestExemplar(Map<String, Object> exemplarData) {
        initCollections();
        String question = (String) exemplarData.get("question");
        String sql = (String) exemplarData.get("sql");
        String domain = (String) exemplarData.get("domain");
        String summary = (String) exemplarData.get("summary");
        String previousQuestion = (String) exemplarData.get("previousQuestion");
        String previousSql = (String) exemplarData.get("previousSql");

        if (question == null || question.isBlank() || sql == null || sql.isBlank()) {
            throw new IllegalArgumentException(
                    "Question and SQL are required for exemplar ingestion");
        }

        // Embed the semantic question intent (include prior context if it was a multi-turn
        // follow-up)
        StringBuilder embedText = new StringBuilder();
        if (previousQuestion != null && !previousQuestion.isBlank()) {
            embedText.append("Prior Question: ").append(previousQuestion.trim()).append("\n");
        }
        embedText.append("Question: ").append(question.trim());

        List<Float> embedding = llmClient.embed(embedText.toString());
        if (embedding == null || embedding.isEmpty()) {
            throw new RuntimeException("Failed to generate embedding for exemplar");
        }

        String documentId = UUID.randomUUID().toString();
        String createdAt = java.time.Instant.now().toString();

        Map<String, Object> payload = new HashMap<>();
        payload.put("documentId", documentId);
        payload.put("title", question.trim());
        payload.put("question", question.trim());
        payload.put("sql", sql.trim());
        payload.put("domain", domain != null ? domain.trim() : "SURVEILLANCE");
        payload.put("summary", summary != null ? summary.trim() : "");
        payload.put("previousQuestion", previousQuestion != null ? previousQuestion.trim() : "");
        payload.put("previousSql", previousSql != null ? previousSql.trim() : "");
        payload.put("text", sql.trim());
        payload.put(
                "fullDocument",
                "Question: "
                        + question.trim()
                        + "\n\nVerified SQL:\n"
                        + sql.trim()
                        + (summary != null && !summary.isBlank()
                                ? "\n\nSummary:\n" + summary.trim()
                                : ""));
        payload.put("chunkIndex", 0);
        payload.put("totalChunks", 1);
        payload.put("isExemplar", true);
        payload.put("createdAt", createdAt);

        Map<String, Object> point = new HashMap<>();
        point.put("id", UUID.randomUUID().toString());
        point.put("vector", embedding);
        point.put("payload", payload);

        try {
            String url = qdrantUrl + "/collections/ttd_verified_exemplars/points?wait=true";
            Map<String, Object> body = Map.of("points", List.of(point));
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            ResponseEntity<Map> response =
                    restTemplate.exchange(url, HttpMethod.PUT, entity, Map.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new RuntimeException(
                        "Qdrant exemplar insertion returned status " + response.getStatusCode());
            }
            log.info("Indexed verified exemplar documentId={} domain={}", documentId, domain);
        } catch (Exception e) {
            log.error("Failed to insert exemplar into Qdrant: {}", e.getMessage());
            throw new RuntimeException("Qdrant exemplar insertion failed: " + e.getMessage(), e);
        }
    }

    private List<String> createSemanticChunks(String text, int targetChunkSize) {
        List<String> chunks = new ArrayList<>();
        String[] paragraphs = text.split("\n\n+");
        StringBuilder currentChunk = new StringBuilder();

        for (String para : paragraphs) {
            String cleanPara = para.trim();
            if (cleanPara.isEmpty()) continue;

            if (currentChunk.length() + cleanPara.length() + 2 <= targetChunkSize) {
                if (currentChunk.length() > 0) currentChunk.append("\n\n");
                currentChunk.append(cleanPara);
            } else {
                if (currentChunk.length() > 0) {
                    chunks.add(currentChunk.toString());
                    currentChunk.setLength(0);
                }
                if (cleanPara.length() <= targetChunkSize) {
                    currentChunk.append(cleanPara);
                } else {
                    String[] lines = cleanPara.split("\n+");
                    for (String line : lines) {
                        String cleanLine = line.trim();
                        if (cleanLine.isEmpty()) continue;
                        if (currentChunk.length() + cleanLine.length() + 1 <= targetChunkSize) {
                            if (currentChunk.length() > 0) currentChunk.append(" ");
                            currentChunk.append(cleanLine);
                        } else {
                            if (currentChunk.length() > 0) {
                                chunks.add(currentChunk.toString());
                                currentChunk.setLength(0);
                            }
                            currentChunk.append(cleanLine);
                        }
                    }
                }
            }
        }
        if (currentChunk.length() > 0) {
            chunks.add(currentChunk.toString());
        }
        return chunks;
    }

    /** Lists all uploaded documents in a collection, grouping chunk points by parent document. */
    @SuppressWarnings("unchecked")
    public List<VectorDocumentDTO> listDocuments(String collection, int limit) {
        Map<String, VectorDocumentDTO> documentMap = new LinkedHashMap<>();
        try {
            initCollections();
            String url = qdrantUrl + "/collections/" + collection + "/points/scroll";

            Map<String, Object> body = new HashMap<>();
            body.put("limit", Math.max(1, Math.min(limit * 5, 1000))); // Allow scrolling all chunks
            body.put("with_payload", true);
            body.put("with_vector", false);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            ResponseEntity<Map> response =
                    restTemplate.exchange(url, HttpMethod.POST, entity, Map.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map<String, Object> result = (Map<String, Object>) response.getBody().get("result");
                if (result != null && result.containsKey("points")) {
                    List<Map<String, Object>> points =
                            (List<Map<String, Object>>) result.get("points");
                    Map<String, Map<Integer, String>> chunksByDoc = new HashMap<>();

                    for (Map<String, Object> point : points) {
                        String pointId = String.valueOf(point.get("id"));
                        Map<String, Object> payload = (Map<String, Object>) point.get("payload");

                        String docId =
                                payload != null && payload.containsKey("documentId")
                                        ? String.valueOf(payload.get("documentId"))
                                        : pointId;

                        String title =
                                payload != null && payload.containsKey("title")
                                        ? (String) payload.get("title")
                                        : "Untitled Concept";

                        String text =
                                payload != null && payload.containsKey("text")
                                        ? (String) payload.get("text")
                                        : "";

                        String fullDocument =
                                payload != null && payload.containsKey("fullDocument")
                                        ? (String) payload.get("fullDocument")
                                        : null;

                        Integer chunkIndex =
                                payload != null && payload.get("chunkIndex") instanceof Number
                                        ? ((Number) payload.get("chunkIndex")).intValue()
                                        : 0;
                        chunksByDoc
                                .computeIfAbsent(docId, k -> new TreeMap<>())
                                .put(chunkIndex, text);

                        String createdAt =
                                payload != null && payload.containsKey("createdAt")
                                        ? (String) payload.get("createdAt")
                                        : null;

                        Integer totalChunks =
                                payload != null && payload.get("totalChunks") instanceof Number
                                        ? ((Number) payload.get("totalChunks")).intValue()
                                        : 1;

                        String question =
                                payload != null && payload.containsKey("question")
                                        ? (String) payload.get("question")
                                        : null;
                        String sql =
                                payload != null && payload.containsKey("sql")
                                        ? (String) payload.get("sql")
                                        : null;
                        String domain =
                                payload != null && payload.containsKey("domain")
                                        ? (String) payload.get("domain")
                                        : null;
                        String summary =
                                payload != null && payload.containsKey("summary")
                                        ? (String) payload.get("summary")
                                        : null;
                        String prevQ =
                                payload != null && payload.containsKey("previousQuestion")
                                        ? (String) payload.get("previousQuestion")
                                        : null;
                        String prevSql =
                                payload != null && payload.containsKey("previousSql")
                                        ? (String) payload.get("previousSql")
                                        : null;
                        Boolean isExemplar =
                                payload != null
                                        && (Boolean.TRUE.equals(payload.get("isExemplar"))
                                                || sql != null);

                        if (isExemplar) {
                            if (sql != null && !sql.isBlank()) text = sql;
                            if (question != null && !question.isBlank()) title = question;
                        }

                        if (!documentMap.containsKey(docId)) {
                            List<String> pointIds = new ArrayList<>();
                            pointIds.add(pointId);

                            documentMap.put(
                                    docId,
                                    VectorDocumentDTO.builder()
                                            .id(docId)
                                            .documentId(docId)
                                            .title(title)
                                            .text(
                                                    fullDocument != null && !fullDocument.isBlank()
                                                            ? fullDocument
                                                            : text)
                                            .fullDocument(
                                                    fullDocument != null && !fullDocument.isBlank()
                                                            ? fullDocument
                                                            : null)
                                            .totalChunks(totalChunks)
                                            .createdAt(createdAt)
                                            .pointIds(pointIds)
                                            .question(question)
                                            .sql(sql)
                                            .domain(domain)
                                            .summary(summary)
                                            .previousQuestion(prevQ)
                                            .previousSql(prevSql)
                                            .isExemplar(isExemplar)
                                            .build());
                        } else {
                            VectorDocumentDTO existing = documentMap.get(docId);
                            if (existing.getPointIds() != null) {
                                existing.getPointIds().add(pointId);
                            }
                            if (existing.getTotalChunks() == null
                                    || existing.getTotalChunks() < totalChunks) {
                                existing.setTotalChunks(totalChunks);
                            }
                            if (fullDocument != null
                                    && !fullDocument.isBlank()
                                    && (existing.getFullDocument() == null
                                            || existing.getFullDocument().isBlank())) {
                                existing.setFullDocument(fullDocument);
                                existing.setText(fullDocument);
                            }
                        }
                    }

                    for (Map.Entry<String, VectorDocumentDTO> entry : documentMap.entrySet()) {
                        VectorDocumentDTO doc = entry.getValue();
                        if (doc.getFullDocument() == null || doc.getFullDocument().isBlank()) {
                            Map<Integer, String> chunks = chunksByDoc.get(entry.getKey());
                            if (chunks != null && !chunks.isEmpty()) {
                                String combined = String.join("\n\n", chunks.values());
                                doc.setFullDocument(combined);
                                doc.setText(combined);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn(
                    "Failed to list documents from Qdrant collection '{}': {}",
                    collection,
                    e.getMessage());
        }
        return new ArrayList<>(documentMap.values());
    }

    /** Deletes all chunk points belonging to a parent document from Qdrant. */
    @SuppressWarnings("unchecked")
    public void deleteDocument(String collection, String documentId) {
        try {
            initCollections();

            // 1. Try deleting via Qdrant filter on documentId
            try {
                String filterDeleteUrl =
                        qdrantUrl + "/collections/" + collection + "/points/delete?wait=true";
                Map<String, Object> filterBody =
                        Map.of(
                                "filter",
                                Map.of(
                                        "must",
                                        List.of(
                                                Map.of(
                                                        "key",
                                                        "documentId",
                                                        "match",
                                                        Map.of("value", documentId)))));

                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                HttpEntity<Map<String, Object>> entity = new HttpEntity<>(filterBody, headers);
                restTemplate.exchange(filterDeleteUrl, HttpMethod.POST, entity, Map.class);
            } catch (Exception filterEx) {
                log.debug(
                        "Filter delete on documentId '{}' returned: {}",
                        documentId,
                        filterEx.getMessage());
            }

            // 2. Also delete point directly if documentId matches a point UUID
            String directDeleteUrl =
                    qdrantUrl + "/collections/" + collection + "/points/delete?wait=true";
            Map<String, Object> directBody = Map.of("points", List.of(documentId));
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(directBody, headers);
            restTemplate.exchange(directDeleteUrl, HttpMethod.POST, entity, Map.class);

            log.info(
                    "Successfully deleted document '{}' from collection '{}'",
                    documentId,
                    collection);
        } catch (Exception e) {
            log.error("Failed to delete document '{}' from Qdrant: {}", documentId, e.getMessage());
            throw new RuntimeException("Qdrant document deletion failed: " + e.getMessage(), e);
        }
    }

    /** Searches Qdrant for top matching chunks with similarity scores and chunk index context. */
    @SuppressWarnings("unchecked")
    public List<VectorDocumentDTO> searchDocuments(
            String collection, List<Float> vector, int limit) {
        List<VectorDocumentDTO> results = new ArrayList<>();
        try {
            initCollections();
            String url = qdrantUrl + "/collections/" + collection + "/points/search";

            Map<String, Object> body = new HashMap<>();
            body.put("vector", vector);
            body.put("limit", Math.max(1, Math.min(limit, 50)));
            body.put("with_payload", true);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            ResponseEntity<Map> response =
                    restTemplate.exchange(url, HttpMethod.POST, entity, Map.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                List<Map<String, Object>> matches =
                        (List<Map<String, Object>>) response.getBody().get("result");
                if (matches != null) {
                    for (Map<String, Object> match : matches) {
                        String pointId = String.valueOf(match.get("id"));
                        Double score =
                                match.get("score") instanceof Number
                                        ? ((Number) match.get("score")).doubleValue()
                                        : null;

                        Map<String, Object> payload = (Map<String, Object>) match.get("payload");
                        String docId = pointId;
                        String title = "Untitled Concept";
                        String chunkText = "";
                        String fullDocument = "";
                        String createdAt = null;
                        Integer chunkIndex = 0;
                        Integer totalChunks = 1;

                        if (payload != null) {
                            docId =
                                    payload.containsKey("documentId")
                                            ? String.valueOf(payload.get("documentId"))
                                            : pointId;
                            title =
                                    payload.containsKey("title")
                                            ? (String) payload.get("title")
                                            : "Untitled Concept";
                            chunkText =
                                    payload.containsKey("text") ? (String) payload.get("text") : "";
                            fullDocument =
                                    payload.containsKey("fullDocument")
                                            ? (String) payload.get("fullDocument")
                                            : chunkText;
                            createdAt =
                                    payload.containsKey("createdAt")
                                            ? (String) payload.get("createdAt")
                                            : null;
                            if (payload.get("chunkIndex") instanceof Number) {
                                chunkIndex = ((Number) payload.get("chunkIndex")).intValue();
                            }
                            if (payload.get("totalChunks") instanceof Number) {
                                totalChunks = ((Number) payload.get("totalChunks")).intValue();
                            }
                        }

                        String question =
                                payload != null && payload.containsKey("question")
                                        ? (String) payload.get("question")
                                        : null;
                        String sql =
                                payload != null && payload.containsKey("sql")
                                        ? (String) payload.get("sql")
                                        : null;
                        String domain =
                                payload != null && payload.containsKey("domain")
                                        ? (String) payload.get("domain")
                                        : null;
                        String summary =
                                payload != null && payload.containsKey("summary")
                                        ? (String) payload.get("summary")
                                        : null;
                        String prevQ =
                                payload != null && payload.containsKey("previousQuestion")
                                        ? (String) payload.get("previousQuestion")
                                        : null;
                        String prevSql =
                                payload != null && payload.containsKey("previousSql")
                                        ? (String) payload.get("previousSql")
                                        : null;
                        Boolean isExemplar =
                                payload != null
                                        && (Boolean.TRUE.equals(payload.get("isExemplar"))
                                                || sql != null
                                                || "ttd_verified_exemplars"
                                                        .equalsIgnoreCase(collection));

                        if (isExemplar) {
                            if (sql != null && !sql.isBlank()) chunkText = sql;
                            if (question != null && !question.isBlank()) title = question;
                        } else {
                            // Only bound prose text chunks for generic unstructured documents,
                            // never an exemplar SQL
                            if (chunkText != null && chunkText.length() > 350) {
                                chunkText = chunkText.substring(0, 350).trim() + "...";
                            }
                        }

                        results.add(
                                VectorDocumentDTO.builder()
                                        .id(pointId)
                                        .documentId(docId)
                                        .title(title)
                                        .text(chunkText)
                                        .fullDocument(fullDocument)
                                        .chunkIndex(chunkIndex)
                                        .totalChunks(totalChunks)
                                        .createdAt(createdAt)
                                        .score(score)
                                        .question(question)
                                        .sql(sql)
                                        .domain(domain)
                                        .summary(summary)
                                        .previousQuestion(prevQ)
                                        .previousSql(prevSql)
                                        .isExemplar(isExemplar)
                                        .build());
                    }
                }
            }
        } catch (Exception e) {
            log.warn(
                    "Qdrant search failed for collection '{}': {}. Falling back without matches.",
                    collection,
                    e.getMessage());
        }
        return results;
    }

    /** Searches Qdrant for detailed snippets with relevance scores for UI transparency. */
    public List<com.processing.query.dto.ContextInfoDTO.ToolChunkSnippet> searchSnippetsByKeywords(
            String collection, List<String> keywords, int limitPerKeyword) {
        if (keywords == null || keywords.isEmpty()) {
            return List.of();
        }
        initCollections();
        Set<String> seen = new LinkedHashSet<>();
        List<com.processing.query.dto.ContextInfoDTO.ToolChunkSnippet> snippets = new ArrayList<>();

        for (String kw : keywords) {
            if (kw == null || kw.isBlank()) continue;
            String trimmedKw = kw.trim();
            try {
                List<Float> embedding = llmClient.embed(trimmedKw);
                if (embedding == null || embedding.isEmpty()) continue;

                List<VectorDocumentDTO> matches =
                        searchDocuments(collection, embedding, limitPerKeyword);
                for (VectorDocumentDTO match : matches) {
                    if (match.getScore() != null && match.getScore() < 0.10) {
                        continue;
                    }
                    String text = match.getText();
                    if (text != null && !text.isBlank() && seen.add(text)) {
                        String clean =
                                text.length() > 350 ? text.substring(0, 350).trim() + "..." : text;
                        snippets.add(
                                com.processing.query.dto.ContextInfoDTO.ToolChunkSnippet.builder()
                                        .title(match.getTitle())
                                        .section(
                                                "Chunk "
                                                        + (match.getChunkIndex() != null
                                                                ? match.getChunkIndex() + 1
                                                                : 1))
                                        .score(
                                                match.getScore() != null
                                                        ? Math.round(match.getScore() * 1000.0)
                                                                / 1000.0
                                                        : null)
                                        .preview(clean)
                                        .build());
                    }
                }
            } catch (Exception e) {
                log.warn(
                        "Knowledge snippet retrieval failed collection={} error={}",
                        collection,
                        e.getMessage());
            }
        }
        return snippets;
    }

    /** Searches Qdrant for verified query exemplars without truncating the SQL query. */
    public List<String> searchExemplars(String query, int limit) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        initCollections();
        List<String> results = new ArrayList<>();
        try {
            List<Float> embedding = llmClient.embed(query.trim());
            if (embedding == null || embedding.isEmpty()) {
                return List.of();
            }

            List<VectorDocumentDTO> matches =
                    searchDocuments("ttd_verified_exemplars", embedding, limit);
            for (VectorDocumentDTO match : matches) {
                if (match.getScore() != null && match.getScore() < 0.15) {
                    continue;
                }
                StringBuilder sb = new StringBuilder();
                String q = match.getQuestion() != null ? match.getQuestion() : match.getTitle();
                String s = match.getSql() != null ? match.getSql() : match.getText();
                sb.append("Question: ").append(q).append("\n");
                if (match.getPreviousQuestion() != null && !match.getPreviousQuestion().isBlank()) {
                    sb.append("Prior Context Question: ")
                            .append(match.getPreviousQuestion())
                            .append("\n");
                }
                sb.append("Verified SQL:\n").append(s);
                results.add(sb.toString());
            }
        } catch (Exception e) {
            log.warn("Exemplar retrieval failed error={}", e.getMessage());
        }
        return results;
    }

    /** Queries Qdrant for top matching chunks formatted for prompt context injection. */
    @SuppressWarnings("unchecked")
    public List<String> search(String collection, List<Float> vector, int limit) {
        List<String> results = new ArrayList<>();
        try {
            initCollections();
            String url = qdrantUrl + "/collections/" + collection + "/points/search";

            Map<String, Object> body = new HashMap<>();
            body.put("vector", vector);
            body.put("limit", Math.max(1, Math.min(limit, 10)));
            body.put("with_payload", true);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            ResponseEntity<Map> response =
                    restTemplate.exchange(url, HttpMethod.POST, entity, Map.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                List<Map<String, Object>> matches =
                        (List<Map<String, Object>>) response.getBody().get("result");
                if (matches != null) {
                    for (Map<String, Object> match : matches) {
                        Map<String, Object> payload = (Map<String, Object>) match.get("payload");
                        if (payload != null && payload.containsKey("text")) {
                            String title = (String) payload.get("title");
                            String chunkText = (String) payload.get("text");
                            if (chunkText != null && chunkText.length() > 350) {
                                chunkText = chunkText.substring(0, 350).trim() + "...";
                            }
                            if (title != null
                                    && !title.isBlank()
                                    && chunkText != null
                                    && !chunkText.startsWith(title)) {
                                results.add(title + ": " + chunkText);
                            } else if (chunkText != null) {
                                results.add(chunkText);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn(
                    "Qdrant search failed for collection '{}': {}. Falling back without matches.",
                    collection,
                    e.getMessage());
        }
        return results;
    }

    /** Clears all points from a specific Qdrant collection by recreating it. */
    public void clearCollection(String collection) {
        try {
            String url = qdrantUrl + "/collections/" + collection;
            try {
                restTemplate.exchange(url, HttpMethod.DELETE, null, Map.class);
                log.info("Deleted Qdrant collection '{}'", collection);
            } catch (Exception e) {
                log.warn("Collection '{}' delete skipped: {}", collection, e.getMessage());
            }
            createCollection(collection);
            log.info("Recreated empty Qdrant collection '{}'", collection);
        } catch (Exception e) {
            log.error("Failed to clear Qdrant collection '{}': {}", collection, e.getMessage());
            throw new RuntimeException("Qdrant collection clear failed: " + e.getMessage(), e);
        }
    }

    /** Clears all Qdrant vector collections. */
    public void clearAllCollections() {
        clearCollection("medical_info");
    }
}
