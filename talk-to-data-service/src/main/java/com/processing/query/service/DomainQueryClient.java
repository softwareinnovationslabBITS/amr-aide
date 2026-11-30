package com.processing.query.service;

import com.processing.query.dto.QueryExecutionRequest;
import com.processing.query.dto.QueryExecutionResponse;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class DomainQueryClient {

    private final RestTemplate restTemplate;

    @Value("${surveillance.query.url}")
    private String surveillanceQueryUrl;

    @Value("${clinical.query.url}")
    private String clinicalQueryUrl;

    @Value("${ai.service.user-id:${metadata.service.user-id:amr-ai-agent}}")
    private String serviceUserId;

    @Value("${ai.service.user-email:${metadata.service.user-email:ai-agent@local}}")
    private String serviceUserEmail;

    @Value("${ai.service.user-role:${metadata.service.user-role:ADMIN}}")
    private String serviceUserRole;

    public QueryExecutionResponse execute(QueryDomain domain, QueryExecutionRequest request) {
        String url = domain == QueryDomain.SURVEILLANCE ? surveillanceQueryUrl : clinicalQueryUrl;
        HttpEntity<QueryExecutionRequest> entity = new HttpEntity<>(request, buildHeaders());
        try {
            ResponseEntity<QueryExecutionResponse> response =
                    restTemplate.exchange(
                            url, HttpMethod.POST, entity, QueryExecutionResponse.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new IllegalStateException("Domain query execution failed for " + domain);
            }
            return response.getBody();
        } catch (org.springframework.web.client.HttpStatusCodeException e) {
            String responseBody = e.getResponseBodyAsString();
            log.warn("Domain query client error response from {}: {}", url, responseBody);
            throw new IllegalArgumentException(
                    responseBody != null && !responseBody.isBlank() ? responseBody : e.getMessage(),
                    e);
        }
    }

    private HttpHeaders buildHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-User-ID", serviceUserId);
        headers.set("X-User-Email", serviceUserEmail);
        headers.set("X-User-Role", serviceUserRole);

        var auth =
                org.springframework.security.core.context.SecurityContextHolder.getContext()
                        .getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            headers.set("X-Initiating-User-ID", auth.getName());
            String authRoles =
                    auth.getAuthorities().stream()
                            .map(org.springframework.security.core.GrantedAuthority::getAuthority)
                            .collect(java.util.stream.Collectors.joining(","));
            headers.set("X-Initiating-User-Role", authRoles);
        }

        String traceId = org.slf4j.MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            headers.set("X-Trace-ID", traceId);
        }
        return headers;
    }
}
