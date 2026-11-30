package com.processing.query.service;

import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.model.QueryDomain;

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
import org.springframework.web.util.UriComponentsBuilder;

@Service
@RequiredArgsConstructor
@Slf4j
public class MetadataClient {

    private final RestTemplate restTemplate;

    @Value("${surveillance.metadata.url}")
    private String surveillanceMetadataUrl;

    @Value("${clinical.metadata.url}")
    private String clinicalMetadataUrl;

    @Value("${ai.service.user-id:${metadata.service.user-id:amr-ai-agent}}")
    private String serviceUserId;

    @Value("${ai.service.user-email:${metadata.service.user-email:ai-agent@local}}")
    private String serviceUserEmail;

    @Value("${ai.service.user-role:${metadata.service.user-role:ADMIN}}")
    private String serviceUserRole;

    public SchemaMetadataResponse fetchMetadata(QueryDomain domain, boolean includeExtras) {
        String baseUrl =
                domain == QueryDomain.SURVEILLANCE ? surveillanceMetadataUrl : clinicalMetadataUrl;
        String url =
                UriComponentsBuilder.fromUriString(baseUrl)
                        .queryParam("includeExtras", includeExtras)
                        .toUriString();

        HttpEntity<Void> entity = new HttpEntity<>(buildHeaders());
        ResponseEntity<SchemaMetadataResponse> response =
                restTemplate.exchange(url, HttpMethod.GET, entity, SchemaMetadataResponse.class);

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new IllegalStateException("Failed to fetch schema metadata for " + domain);
        }
        return response.getBody();
    }

    @SuppressWarnings("unchecked")
    public java.util.Map<String, java.util.List<String>> fetchGroundTruthValues(
            QueryDomain domain) {
        String base =
                domain == QueryDomain.SURVEILLANCE
                        ? "http://surveillance-analytical-service:8081/api/surveillance/metadata/values"
                        : "http://clinical-analytical-service:8086/api/clinical/metadata/values";
        try {
            HttpEntity<Void> entity = new HttpEntity<>(buildHeaders());
            ResponseEntity<java.util.Map> response =
                    restTemplate.exchange(base, HttpMethod.GET, entity, java.util.Map.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                return (java.util.Map<String, java.util.List<String>>) response.getBody();
            }
        } catch (Exception e) {
            log.warn("Failed to fetch ground truth values from {}: {}", domain, e.getMessage());
        }
        return java.util.Map.of();
    }

    private HttpHeaders buildHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-User-ID", serviceUserId);
        headers.set("X-User-Email", serviceUserEmail);
        headers.set("X-User-Role", serviceUserRole);
        String traceId = org.slf4j.MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            headers.set("X-Trace-ID", traceId);
        }
        return headers;
    }
}
