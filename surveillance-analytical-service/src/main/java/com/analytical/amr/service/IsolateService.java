package com.analytical.amr.service;

import com.analytical.amr.entity.Isolate;
import com.analytical.amr.repository.IsolateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class IsolateService {

    @lombok.Value
    public static class BatchSaveOutcome {
        int inserted;
        int duplicates;
        int failed;
    }

    private final IsolateRepository isolateRepository;
    private final PlatformTransactionManager transactionManager;

    /** Retrieves all isolates from the database. */
    public List<Isolate> getAllIsolates() {
        log.debug("Fetching all isolates");
        return isolateRepository.findAll();
    }

    /** Persists a single isolate in a new transaction. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Isolate saveIsolate(Isolate isolate) {
        log.debug("Saving isolate");
        return isolateRepository.save(isolate);
    }

    /**
     * Saves an isolate only if it does not already exist (by csvIsolateId + year).
     * Returns true if the isolate was newly inserted, false if it was a duplicate.
     * This avoids the Hibernate SQL exception log spam that occurs with blind
     * insert + catch DataIntegrityViolationException.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean saveIsolateIfAbsent(Isolate isolate) {
        return saveIsolateIfAbsentInternal(isolate);
    }

    private boolean saveIsolateIfAbsentInternal(Isolate isolate) {
        Optional<Isolate> existing = isolateRepository.findBySourceUploadIdAndCsvIsolateIdAndYear(
            isolate.getSourceUploadId(),
                isolate.getCsvIsolateId(),
                isolate.getYear());

        if (existing.isPresent()) {
            Isolate persisted = existing.get();
            if (Boolean.TRUE.equals(persisted.getIsDeleted())) {
                persisted.setIsDeleted(false);
                persisted.setSourceUploadId(isolate.getSourceUploadId());
                persisted.setUpdatedBy(isolate.getUpdatedBy());
                isolateRepository.save(persisted);
                return true;
            }
            return false;
        }

        try {
            isolateRepository.save(isolate);
            return true;
        } catch (DataIntegrityViolationException e) {
            log.debug("Duplicate isolate detected on save: sourceUploadId={}, csvIsolateId={}, year={}",
                    isolate.getSourceUploadId(), isolate.getCsvIsolateId(), isolate.getYear());
            return false;
        }
    }

    /** Retrieves an isolate by its primary key. */
    public Optional<Isolate> getIsolateById(Long id) {
        log.debug("Fetching isolate with ID: {}", id);
        return isolateRepository.findById(id);
    }

    /** Persists a batch of isolates in a single transaction. */
    public List<Isolate> saveAll(List<Isolate> isolates) {
        log.debug("Saving batch of isolates: {}", isolates.size());
        return isolateRepository.saveAll(isolates);
    }

    /**
     * Saves isolates one by one, skipping duplicates and logging errors.
     */
    public List<Isolate> saveAllWithDuplicateHandling(List<Isolate> isolates) {
        List<Isolate> successfullySaved = new ArrayList<>();
        for (Isolate isolate : isolates) {
            try {
                Isolate saved = isolateRepository.save(isolate);
                successfullySaved.add(saved);
            } catch (DataIntegrityViolationException e) {
                log.debug("Skipping duplicate isolate with ID: {}", isolate.getIsolateId());
            } catch (Exception e) {
                log.error("Error saving isolate with ID: {}", isolate.getIsolateId(), e);
            }
        }
        log.debug("Successfully saved {}/{} isolates", successfullySaved.size(), isolates.size());
        return successfullySaved;
    }

    /** Soft-deletes all isolates that originated from one upload job source UUID. */
    @Transactional
    public int softDeleteBySourceUploadId(UUID sourceUploadId, String updatedBy) {
        return isolateRepository.softDeleteBySourceUploadId(sourceUploadId, updatedBy, LocalDateTime.now());
    }

    /** Toggles active state for isolates that originated from one upload source UUID. */
    @Transactional
    public int setActiveBySourceUploadId(UUID sourceUploadId, boolean isActive, String updatedBy) {
        return isolateRepository.setActiveBySourceUploadId(sourceUploadId, isActive, updatedBy, LocalDateTime.now());
    }

    /**
     * Persists isolates in batch for throughput; falls back to duplicate-safe single
     * writes when a uniqueness conflict is detected.
     */
    @Transactional
    public BatchSaveOutcome saveIsolatesBatch(List<Isolate> isolates) {
        if (isolates == null || isolates.isEmpty()) return new BatchSaveOutcome(0, 0, 0);
        UUID job = isolates.get(0).getSourceUploadId();
        if (job == null || isolates.stream().anyMatch(row -> !job.equals(row.getSourceUploadId())))
            throw new IllegalArgumentException("A batch must belong to one source upload");
        record Key(String sourceId, Integer year) { }
        java.util.Set<Key> seen = new java.util.HashSet<>();
        for (Isolate existing : isolateRepository.findBySourceUploadIdAndCsvIsolateIdIn(job,
                isolates.stream().map(Isolate::getCsvIsolateId).distinct().toList()))
            seen.add(new Key(existing.getCsvIsolateId(), existing.getYear()));
        List<Isolate> fresh = new ArrayList<>();
        int duplicates = 0;
        for (Isolate isolate : isolates) {
            if (seen.add(new Key(isolate.getCsvIsolateId(), isolate.getYear()))) fresh.add(isolate);
            else duplicates++;
        }
        isolateRepository.saveAll(fresh);
        isolateRepository.flush();
        return new BatchSaveOutcome(fresh.size(), duplicates, 0);
    }
}
