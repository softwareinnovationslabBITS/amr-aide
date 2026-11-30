package com.processing.query.service;

import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.model.QueryDomain;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class MetadataCache {

    private final Map<QueryDomain, SchemaMetadataResponse> cache = new ConcurrentHashMap<>();
    private final Map<QueryDomain, String> errors = new ConcurrentHashMap<>();
    private final Map<QueryDomain, Instant> lastUpdated = new ConcurrentHashMap<>();

    public Optional<SchemaMetadataResponse> get(QueryDomain domain) {
        return Optional.ofNullable(cache.get(domain));
    }

    public Optional<String> getError(QueryDomain domain) {
        return Optional.ofNullable(errors.get(domain));
    }

    public Optional<Instant> getLastUpdated(QueryDomain domain) {
        return Optional.ofNullable(lastUpdated.get(domain));
    }

    public void update(QueryDomain domain, SchemaMetadataResponse metadata) {
        cache.put(domain, metadata);
        errors.remove(domain);
        lastUpdated.put(domain, Instant.now());
    }

    public void markError(QueryDomain domain, String error) {
        errors.put(domain, error);
        cache.remove(domain);
    }

    public Map<QueryDomain, SchemaMetadataResponse> snapshot() {
        return Map.copyOf(cache);
    }
}
