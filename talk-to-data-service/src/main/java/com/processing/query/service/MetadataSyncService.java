package com.processing.query.service;

import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.model.QueryDomain;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class MetadataSyncService {

    private final MetadataClient metadataClient;
    private final MetadataCache metadataCache;

    public void refreshAll(boolean includeExtras) {
        List<QueryDomain> domains = Arrays.asList(QueryDomain.values());
        for (QueryDomain domain : domains) {
            refresh(domain, includeExtras);
        }
    }

    public void refresh(QueryDomain domain, boolean includeExtras) {
        try {
            SchemaMetadataResponse response = metadataClient.fetchMetadata(domain, includeExtras);
            metadataCache.update(domain, response);
            log.info("Schema metadata refreshed for {}", domain);
        } catch (Exception exc) {
            if (exc instanceof org.springframework.web.client.ResourceAccessException || 
                exc.getCause() instanceof java.net.ConnectException) {
                log.warn("Schema metadata service is currently unreachable for {} (retrying in background): {}", domain, exc.getMessage());
            } else {
                log.error("Schema metadata refresh failed for {}", domain, exc);
            }
            metadataCache.markError(domain, exc.getMessage());
        }
    }
}
