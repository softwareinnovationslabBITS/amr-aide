package com.aide.ingestion.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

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
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class TargetDbCatalogService {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${surveillance.metadata.url}")
    private String surveillanceMetadataUrl;

    @Value("${surveillance.values.url}")
    private String surveillanceValuesUrl;

    @Value("${clinical.metadata.url}")
    private String clinicalMetadataUrl;

    @Value("${clinical.values.url}")
    private String clinicalValuesUrl;

    @Value("${ai.service.user-id:amr-ai-agent}")
    private String aiServiceUserId;

    @Value("${ai.service.user-email:ai-agent@local}")
    private String aiServiceUserEmail;

    @Value("${ai.service.user-role:ADMIN}")
    private String aiServiceUserRole;

    private static final long CACHE_TTL_SECONDS = 600; // 10 minutes

    private final Map<String, CachedSchema> schemaCache = new ConcurrentHashMap<>();
    private final Map<String, CachedValues> valuesCache = new ConcurrentHashMap<>();

    private record CachedSchema(JsonNode rootNode, Instant fetchedAt) {
        boolean isValid() {
            return rootNode != null
                    && Instant.now().minusSeconds(CACHE_TTL_SECONDS).isBefore(fetchedAt);
        }
    }

    private record CachedValues(Map<String, List<String>> valuesMap, Instant fetchedAt) {
        boolean isValid() {
            return valuesMap != null
                    && Instant.now().minusSeconds(CACHE_TTL_SECONDS).isBefore(fetchedAt);
        }
    }

    public String getFormattedTargetSchemaPrompt(String domain) {
        String normalizedDomain = requireDomain(domain);
        JsonNode schema = getOrFetchSchema(normalizedDomain);
        return buildDynamicPromptFromSchema(
                normalizedDomain, schema, getOrFetchValues(normalizedDomain));
    }

    public List<String> getTargetTableNames(String domain) {
        JsonNode schema = getOrFetchSchema(requireDomain(domain));
        List<String> tables = new ArrayList<>();
        for (JsonNode table : schema.get("tables")) {
            String name = table.path("name").asText("");
            if (!name.isBlank() && !name.contains("_p_")) tables.add(name);
        }
        return tables;
    }

    private String requireDomain(String domain) {
        String normalized = domain == null ? "" : domain.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("SURVEILLANCE", "CLINICAL").contains(normalized)) {
            throw new IllegalArgumentException("Target metadata requires Surveillance or Clinical");
        }
        return normalized;
    }

    private JsonNode getOrFetchSchema(String domain) {
        CachedSchema cached = schemaCache.get(domain);
        if (cached != null && cached.isValid()) {
            return cached.rootNode();
        }

        String targetUrl =
                domain.contains("CLINICAL") ? clinicalMetadataUrl : surveillanceMetadataUrl;
        try {
            HttpHeaders headers = createAuthHeaders();
            HttpEntity<Void> request = new HttpEntity<>(headers);
            log.info(
                    "Fetching live schema metadata at runtime from URL: {} using service user: {}",
                    targetUrl,
                    aiServiceUserId);

            ResponseEntity<String> response =
                    restTemplate.exchange(targetUrl, HttpMethod.GET, request, String.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                JsonNode root = objectMapper.readTree(response.getBody());
                if (!root.path("tables").isArray() || root.path("tables").isEmpty()) {
                    throw new IllegalStateException("Target schema has no tables");
                }
                schemaCache.put(domain, new CachedSchema(root, Instant.now()));
                return root;
            }
        } catch (Exception ex) {
            log.warn("Runtime schema discovery failed for URL {}: {}", targetUrl, ex.getMessage());
        }

        throw new IllegalStateException(
                "Target schema unavailable for "
                        + domain
                        + ". Start the analytical service and retry preparation.");
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<String>> getOrFetchValues(String domain) {
        CachedValues cached = valuesCache.get(domain);
        if (cached != null && cached.isValid()) {
            return cached.valuesMap();
        }

        String targetUrl = domain.contains("CLINICAL") ? clinicalValuesUrl : surveillanceValuesUrl;
        try {
            HttpHeaders headers = createAuthHeaders();
            HttpEntity<Void> request = new HttpEntity<>(headers);
            log.info(
                    "Fetching live categorical values from URL: {} using service user: {}",
                    targetUrl,
                    aiServiceUserId);

            ResponseEntity<Map> response =
                    restTemplate.exchange(targetUrl, HttpMethod.GET, request, Map.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map<String, List<String>> raw = (Map<String, List<String>>) response.getBody();
                valuesCache.put(domain, new CachedValues(raw, Instant.now()));
                return raw;
            }
        } catch (Exception ex) {
            log.warn(
                    "Runtime categorical values retrieval failed for URL {}: {}",
                    targetUrl,
                    ex.getMessage());
        }

        return Collections.emptyMap();
    }

    private String buildDynamicPromptFromSchema(
            String domain, JsonNode schemaNode, Map<String, List<String>> values) {
        StringBuilder sb = new StringBuilder();
        JsonNode record = schemaNode.path("ingestionRecord");
        if (!record.isObject() || record.isEmpty())
            throw new IllegalStateException(
                    "Target canonical API record metadata is unavailable for " + domain);
        sb.append("CANONICAL JSON RECORD FIELDS AND TYPES:\n")
                .append(record.toPrettyString())
                .append("\n");
        sb.append(
                "Use these exact JSON property names. Service-managed job/upload identities and"
                    + " audit fields are assigned by the platform.\n");

        sb.append(
                "\n"
                    + "CANONICAL VALUE EXAMPLES (non-exhaustive hints; follow the domain API"
                    + " enums):\n");
        if (values != null) {
            values.forEach(
                    (category, options) -> {
                        if (options != null && !options.isEmpty())
                            sb.append("- ")
                                    .append(category)
                                    .append(": ")
                                    .append(options.stream().limit(12).toList())
                                    .append("\n");
                    });
        }

        return sb.toString();
    }

    private HttpHeaders createAuthHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-User-ID", aiServiceUserId);
        headers.set("X-User-Email", aiServiceUserEmail);
        headers.set("X-User-Role", aiServiceUserRole);
        String traceId = org.slf4j.MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            headers.set("X-Trace-ID", traceId);
        }
        return headers;
    }
}
