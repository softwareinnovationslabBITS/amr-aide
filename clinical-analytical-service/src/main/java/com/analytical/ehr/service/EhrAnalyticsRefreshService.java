package com.analytical.ehr.service;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
@Slf4j
public class EhrAnalyticsRefreshService {

    private static final int MAX_OPERATION_HISTORY = 500;
    private static final Duration OPERATION_RETENTION = Duration.ofHours(24);
    private static final String LAST_CLEARED_AT_KEY = "ehr:cache:lastClearedAt";
    private static final DateTimeFormatter MINUTE_GRANULARITY_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public enum MaintenanceStatus {
        RUNNING,
        SUCCESS,
        FAILED
    }

    public record MaintenanceOperation(
            String operationId,
            MaintenanceStatus status,
            String reason,
            String message,
            Instant startedAt,
            Instant finishedAt,
            long deletedKeys) {
    }

    private static final List<String> CACHE_NAMES = List.of(
            "antibiogram",
            "ehrWardSummary",
            "ehrAgeSummary",
            "ehrScatterAll",
            "ehrGenderSummary",
            "ehrGenderDistribution",
            "ehrWardDistribution",
            "ehrAgeDistribution",
            "ehrAwareSummary",
            "ehrCultureSourceSummary",
            "ehrStayDurationSummary",
            "ehrMdrSummary",
            "ehrExploratoryCharts"
    );

    private static final List<String> REDIS_KEY_PATTERNS = List.of(
            "ehr::*",
            "ehr:job:*"
    );

    private static final List<String> MATERIALIZED_VIEWS = List.of(
            "mv_ehr_antibiogram_fact",
            "mv_ehr_scatter_day_summary",
            "mv_ehr_ward_resistance_summary",
            "mv_ehr_age_resistance_summary",
            "mv_ehr_gender_resistance_summary",
            "mv_ehr_gender_distribution",
            "mv_ehr_ward_distribution",
            "mv_ehr_age_distribution",
            "mv_ehr_aware_summary",
            "mv_ehr_culture_source_summary",
            "mv_ehr_stay_duration_summary",
            "mv_ehr_mdr_summary"
    );

    private final JdbcTemplate jdbcTemplate;
    private final CacheManager cacheManager;
    private final RedisTemplate<String, Object> redisTemplate;
    private final Map<String, MaintenanceOperation> operations = new ConcurrentHashMap<>();
    private final Map<String, Set<SseEmitter>> operationSubscribers = new ConcurrentHashMap<>();
    private final ExecutorService maintenanceExecutor = Executors.newSingleThreadExecutor();

    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void onApplicationReady() {
        evictAggregateCaches();
        log.info("Clinical aggregate caches cleared after schema initialization");
    }

    public long clearRedisAndRefreshViews(String reason) {
        Set<String> keysToDelete = ConcurrentHashMap.newKeySet();
        for (String pattern : REDIS_KEY_PATTERNS) {
            Set<String> keys = redisTemplate.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                keysToDelete.addAll(keys);
            }
        }

        long deleted = 0L;
        if (!keysToDelete.isEmpty()) {
            deleted = redisTemplate.delete(keysToDelete);
        }

        refreshViewsAndCaches(reason);
        setLastClearedAtNow();
        return deleted;
    }

    /** Returns the most recent successful cache clear time, formatted to minute granularity. */
    public String getLastClearedAt() {
        Object value = redisTemplate.opsForValue().get(LAST_CLEARED_AT_KEY);
        return value == null ? "" : value.toString();
    }

    public String startAsyncClearRedisAndRefreshViews(String reason) {
        String operationId = UUID.randomUUID().toString();
        Instant startedAt = Instant.now();
        MaintenanceOperation runningOperation = new MaintenanceOperation(
                operationId,
                MaintenanceStatus.RUNNING,
                reason,
                "EHR cache maintenance started",
                startedAt,
                null,
                0L);
        operations.put(operationId, runningOperation);
        pruneOperationHistory();
        publishOperation(runningOperation);

        maintenanceExecutor.submit(() -> {
            try {
                long deleted = clearRedisAndRefreshViews(reason + ":" + operationId);
                MaintenanceOperation successOperation = new MaintenanceOperation(
                        operationId,
                        MaintenanceStatus.SUCCESS,
                        reason,
                        "EHR cache cleared (" + deleted + " keys removed) and materialized views refreshed",
                        startedAt,
                        Instant.now(),
                        deleted);
                operations.put(operationId, successOperation);
                pruneOperationHistory();
                publishOperation(successOperation);
            } catch (Exception ex) {
                MaintenanceOperation failedOperation = new MaintenanceOperation(
                        operationId,
                        MaintenanceStatus.FAILED,
                        reason,
                        "EHR cache maintenance failed",
                        startedAt,
                        Instant.now(),
                        0L);
                operations.put(operationId, failedOperation);
                pruneOperationHistory();
                publishOperation(failedOperation);
                log.error("Async EHR cache maintenance failed for operationId={}", operationId, ex);
            }
        });

        return operationId;
    }

    public Optional<SseEmitter> openOperationStream(String operationId) {
        MaintenanceOperation operation = operations.get(operationId);
        if (operation == null) {
            return Optional.empty();
        }

        SseEmitter emitter = new SseEmitter(0L);
        operationSubscribers.computeIfAbsent(operationId, ignored -> ConcurrentHashMap.newKeySet()).add(emitter);

        Runnable cleanup = () -> removeEmitter(operationId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError((ex) -> cleanup.run());

        try {
            sendOperation(emitter, operation);
            if (isTerminal(operation.status())) {
                cleanup.run();
                emitter.complete();
            }
        } catch (IOException ex) {
            cleanup.run();
            emitter.completeWithError(ex);
            return Optional.empty();
        }

        return Optional.of(emitter);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void refreshViewsAndCaches(String reason) {
        log.info("Refreshing EHR materialized views (reason={})", reason);

        for (String viewName : MATERIALIZED_VIEWS) {
            long startedAt = System.currentTimeMillis();
            jdbcTemplate.execute("REFRESH MATERIALIZED VIEW " + viewName);
            long elapsedMs = System.currentTimeMillis() - startedAt;
            log.info("Refreshed EHR materialized view {} in {} ms", viewName, elapsedMs);
        }

        evictAggregateCaches();

        log.info("Completed EHR materialized-view refresh and cache eviction (reason={})", reason);
    }

    private void evictAggregateCaches() {
        for (String cacheName : CACHE_NAMES) {
            Cache cache = cacheManager.getCache(cacheName);
            if (cache != null) {
                cache.clear();
            }
        }
    }

    private void publishOperation(MaintenanceOperation operation) {
        if (operation == null) {
            return;
        }

        Set<SseEmitter> emitters = operationSubscribers.get(operation.operationId());
        if (emitters == null || emitters.isEmpty()) {
            return;
        }

        for (SseEmitter emitter : emitters.toArray(new SseEmitter[0])) {
            try {
                sendOperation(emitter, operation);
                if (isTerminal(operation.status())) {
                    emitter.complete();
                    removeEmitter(operation.operationId(), emitter);
                }
            } catch (IOException ex) {
                removeEmitter(operation.operationId(), emitter);
                emitter.completeWithError(ex);
                log.debug("Failed SSE send for EHR operation={}: {}", operation.operationId(), ex.getMessage());
            }
        }
    }

    private void sendOperation(SseEmitter emitter, MaintenanceOperation operation) throws IOException {
        Map<String, Object> payload = new HashMap<>();
        payload.put("operationId", operation.operationId());
        payload.put("status", operation.status().name().toLowerCase());
        payload.put("message", operation.message());
        payload.put("reason", operation.reason());
        payload.put("startedAt", operation.startedAt().toString());
        payload.put("finishedAt", operation.finishedAt() != null ? operation.finishedAt().toString() : "");
        payload.put("deletedKeys", operation.deletedKeys());
        payload.put("lastClearedAt", getLastClearedAt());

        emitter.send(SseEmitter.event().name("operation").data(payload));
    }

    private void setLastClearedAtNow() {
        String value = LocalDateTime.now()
                .withSecond(0)
                .withNano(0)
                .format(MINUTE_GRANULARITY_FORMATTER);
        redisTemplate.opsForValue().set(LAST_CLEARED_AT_KEY, value);
    }

    private boolean isTerminal(MaintenanceStatus status) {
        return status == MaintenanceStatus.SUCCESS || status == MaintenanceStatus.FAILED;
    }

    private void removeEmitter(String operationId, SseEmitter emitter) {
        Set<SseEmitter> emitters = operationSubscribers.get(operationId);
        if (emitters == null) {
            return;
        }

        emitters.remove(emitter);
        if (emitters.isEmpty()) {
            operationSubscribers.remove(operationId);
        }
    }

    private void pruneOperationHistory() {
        if (operations.size() <= MAX_OPERATION_HISTORY) {
            return;
        }

        Instant cutoff = Instant.now().minus(OPERATION_RETENTION);
        operations.entrySet().removeIf(entry -> {
            MaintenanceOperation operation = entry.getValue();
            return isTerminal(operation.status())
                    && operation.finishedAt() != null
                    && operation.finishedAt().isBefore(cutoff);
        });

        if (operations.size() <= MAX_OPERATION_HISTORY) {
            return;
        }

        List<MaintenanceOperation> terminalOpsByAge = operations.values().stream()
                .filter(op -> isTerminal(op.status()))
                .sorted(Comparator.comparing(op -> op.finishedAt() != null ? op.finishedAt() : op.startedAt()))
                .toList();

        for (MaintenanceOperation operation : terminalOpsByAge) {
            if (operations.size() <= MAX_OPERATION_HISTORY) {
                break;
            }
            operations.remove(operation.operationId());
        }
    }

    @PreDestroy
    public void shutdown() {
        maintenanceExecutor.shutdownNow();
        for (Set<SseEmitter> emitters : operationSubscribers.values()) {
            for (SseEmitter emitter : emitters) {
                emitter.complete();
            }
        }
        operationSubscribers.clear();
        operations.clear();
    }
}
