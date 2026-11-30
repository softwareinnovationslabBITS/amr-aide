package com.processing.query.service;

import com.processing.query.model.QueryDomain;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class MetadataBootstrap implements ApplicationRunner {

    private final MetadataSyncService metadataSyncService;
    private final MetadataCache metadataCache;

    @Override
    public void run(ApplicationArguments args) {
        new Thread(() -> {
            log.info("Starting asynchronous schema metadata bootstrap...");
            int maxAttempts = 12;
            int delaySeconds = 5;
            for (int i = 1; i <= maxAttempts; i++) {
                try {
                    metadataSyncService.refreshAll(false);
                    boolean surveillanceCached = metadataCache.get(QueryDomain.SURVEILLANCE).isPresent();
                    boolean clinicalCached = metadataCache.get(QueryDomain.CLINICAL).isPresent();
                    if (surveillanceCached && clinicalCached) {
                        log.info("Schema metadata bootstrapped successfully for both Surveillance and Clinical on attempt {}", i);
                        break;
                    }
                } catch (Exception e) {
                    log.warn("Attempt {} failed to bootstrap schema metadata: {}", i, e.getMessage());
                }
                log.info("Surveillance/Clinical schema services not ready yet, retrying in {} seconds (attempt {}/{})", delaySeconds, i, maxAttempts);
                try {
                    Thread.sleep(delaySeconds * 1000L);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
                // Exponential backoff, capping at 30 seconds
                delaySeconds = Math.min(delaySeconds * 2, 30);
            }
        }, "metadata-bootstrap-thread").start();
    }
}
