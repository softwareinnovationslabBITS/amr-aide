package com.analytical.ehr.service;

import com.analytical.ehr.taxonomy.TaxonomySnapshot;
import com.analytical.ehr.taxonomy.TaxonomyStore;
import com.analytical.ehr.dto.ingest.BatchIngestResult;
import com.analytical.ehr.dto.ingest.CanonicalClinicalRecordDto;
import com.analytical.ehr.entity.*;
import com.analytical.ehr.repository.DimAntibioticRepository;
import com.analytical.ehr.repository.DimOrganismRepository;
import com.analytical.ehr.repository.DimPatientRepository;
import com.analytical.ehr.util.BoundedLookupCache;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.PreparedStatement;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Service to persist canonical clinical EHR records in bulk. Free from any multi-file CSV join
 * heuristics or dataset-specific flags.
 */
@Service
@Slf4j
public class ClinicalBatchIngestService {

    private final TaxonomyStore taxonomy;
    private final DimPatientRepository patientRepository;
    private final DimOrganismRepository organismRepository;
    private final DimAntibioticRepository antibioticRepository;
    private final JdbcTemplate jdbcTemplate;
    private final PlatformTransactionManager transactionManager;
    private final jakarta.persistence.EntityManager entityManager;

    private final Map<String, DimPatient> patientCache;
    private final Map<String, DimOrganism> organismCache;
    private final Map<String, DimAntibiotic> antibioticCache;

    public ClinicalBatchIngestService(
            DimPatientRepository patientRepository,
            DimOrganismRepository organismRepository,
            DimAntibioticRepository antibioticRepository,
            JdbcTemplate jdbcTemplate,
            PlatformTransactionManager transactionManager,
            jakarta.persistence.EntityManager entityManager,
            TaxonomyStore taxonomy,
            @Value("${CLINICAL_PATIENT_LOOKUP_CACHE_MAX_ENTRIES:250000}") int patientCacheSize,
            @Value("${CLINICAL_ORGANISM_LOOKUP_CACHE_MAX_ENTRIES:20000}") int organismCacheSize,
            @Value("${CLINICAL_ANTIBIOTIC_DIM_LOOKUP_CACHE_MAX_ENTRIES:20000}")
                    int antibioticCacheSize) {
        this.patientRepository = patientRepository;
        this.organismRepository = organismRepository;
        this.antibioticRepository = antibioticRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.transactionManager = transactionManager;
        this.entityManager = entityManager;
        this.taxonomy = taxonomy;
        this.patientCache =
                Collections.synchronizedMap(BoundedLookupCache.create(patientCacheSize));
        this.organismCache =
                Collections.synchronizedMap(BoundedLookupCache.create(organismCacheSize));
        this.antibioticCache =
                Collections.synchronizedMap(BoundedLookupCache.create(antibioticCacheSize));
    }

    private record FactIdentity(
            String jobId,
            String patientId,
            String cultureId,
            Integer organismId,
            Integer antibioticId) {}

    public BatchIngestResult ingestBatch(List<CanonicalClinicalRecordDto> records) {
        if (records == null || records.isEmpty()) {
            return BatchIngestResult.success(0, 0, 0);
        }

        var snapshot = taxonomy.snapshot();
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);

        Map<FactIdentity, FactAmr> uniqueFacts = new LinkedHashMap<>();
        int inBatchDuplicates = 0;
        int inBatchConflicts = 0;
        int parseErrors = 0;
        for (CanonicalClinicalRecordDto dto : records) {
            try {
                FactAmr fact = mapToFact(dto, snapshot);
                FactIdentity uniqueKey =
                        new FactIdentity(
                                fact.getJobId(),
                                fact.getPatient().getPatientId(),
                                fact.getCultureOrderId(),
                                fact.getOrganism().getOrganismId(),
                                fact.getAntibiotic().getAntibioticId());
                FactAmr existing = uniqueFacts.get(uniqueKey);
                if (existing == null) {
                    uniqueFacts.put(uniqueKey, fact);
                } else {
                    inBatchDuplicates++;
                    if (!ClinicalReadingResolver.mergeDuplicate(existing, fact)) inBatchConflicts++;
                }
            } catch (Exception ex) {
                log.warn(
                        "Clinical record mapping failed jobId={} errorType={}",
                        dto.getJobId(),
                        ex.getClass().getSimpleName());
                parseErrors++;
            }
        }

        List<FactAmr> factsToSave = new ArrayList<>(uniqueFacts.values());
        if (factsToSave.isEmpty())
            return BatchIngestResult.success(0, 0, parseErrors, inBatchConflicts);
        try {
            int[] counts =
                    template.execute(
                            status -> {
                                // JDBC fact inserts must see dimension inserts deferred by JPA in
                                // this transaction.
                                entityManager.flush();
                                String jobId = factsToSave.get(0).getJobId();
                                int rowsBefore = countFacts(jobId);
                                int conflictsBefore = countConflicts(jobId);
                                int[][] updates =
                                        jdbcTemplate.batchUpdate(
                                                ClinicalFactSql.UPSERT,
                                                factsToSave,
                                                500,
                                                (PreparedStatement statement, FactAmr fact) -> {
                                                    statement.setString(
                                                            1, fact.getCultureOrderId());
                                                    statement.setString(
                                                            2, fact.getPatient().getPatientId());
                                                    statement.setInt(
                                                            3, fact.getOrganism().getOrganismId());
                                                    statement.setInt(
                                                            4,
                                                            fact.getAntibiotic().getAntibioticId());
                                                    statement.setString(
                                                            5, fact.getCultureDescription());
                                                    statement.setString(
                                                            6,
                                                            fact.getWard() == null
                                                                    ? null
                                                                    : fact.getWard().name());
                                                    statement.setString(
                                                            7,
                                                            fact.getSusceptibility() == null
                                                                    ? null
                                                                    : fact.getSusceptibility()
                                                                            .name());
                                                    if (fact.getResistantTimeToCulture() == null)
                                                        statement.setNull(8, Types.INTEGER);
                                                    else
                                                        statement.setInt(
                                                                8,
                                                                fact.getResistantTimeToCulture());
                                                    statement.setBoolean(
                                                            9,
                                                            Boolean.TRUE.equals(
                                                                    fact
                                                                            .getHadSameClassExposure()));
                                                    setNullableInt(
                                                            statement,
                                                            10,
                                                            fact.getMinDaysSameClass());
                                                    statement.setBoolean(
                                                            11,
                                                            Boolean.TRUE.equals(
                                                                    fact
                                                                            .getHadDiffClassExposure()));
                                                    setNullableInt(
                                                            statement,
                                                            12,
                                                            fact.getMinDaysDiffClass());
                                                    statement.setBoolean(
                                                            13,
                                                            Boolean.TRUE.equals(
                                                                    fact
                                                                            .getHadPriorSameOrganism()));
                                                    setNullableInt(
                                                            statement,
                                                            14,
                                                            fact.getMinDaysPriorSameOrganism());
                                                    statement.setBoolean(
                                                            15,
                                                            Boolean.TRUE.equals(
                                                                    fact
                                                                            .getHadPriorDiffOrganism()));
                                                    setNullableInt(
                                                            statement,
                                                            16,
                                                            fact.getMinDaysPriorDiffOrganism());
                                                    statement.setObject(
                                                            17, fact.getResultObservedAt());
                                                    if (fact.getResultIsPreliminary() == null)
                                                        statement.setNull(18, Types.BOOLEAN);
                                                    else
                                                        statement.setBoolean(
                                                                18, fact.getResultIsPreliminary());
                                                    statement.setBoolean(
                                                            19,
                                                            Boolean.TRUE.equals(
                                                                    fact.getResultConflict()));
                                                    statement.setBoolean(
                                                            20,
                                                            Boolean.TRUE.equals(
                                                                    fact.getIsActive()));
                                                    statement.setString(21, fact.getSite());
                                                    statement.setString(22, fact.getJobId());
                                                    statement.setString(23, fact.getLoadedBy());
                                                    statement.setObject(24, fact.getLoadedAt());
                                                });
                                int conflictsAfter = countConflicts(jobId);
                                int rowsAfter = countFacts(jobId);
                                return new int[] {
                                    updates == null ? 0 : flattenCount(updates),
                                    Math.max(0, conflictsAfter - conflictsBefore),
                                    rowsAfter - rowsBefore
                                };
                            });
            int inserted = counts == null ? 0 : Math.max(0, counts[2]);
            int conflictEvents =
                    counts == null ? inBatchConflicts : Math.max(inBatchConflicts, counts[1]);
            int duplicateEvents =
                    Math.max(0, inBatchDuplicates - inBatchConflicts)
                            + Math.max(0, factsToSave.size() - (counts == null ? 0 : counts[0]));
            int rejected =
                    parseErrors + inBatchConflicts + Math.max(0, conflictEvents - inBatchConflicts);
            int accounted = inserted + duplicateEvents + rejected;
            if (accounted < records.size()) duplicateEvents += records.size() - accounted;
            log.info(
                    "Clinical batch resolved job={} inputRows={} inserted={}"
                        + " duplicateObservations={} conflicts={} rejected={}",
                    factsToSave.get(0).getJobId(),
                    records.size(),
                    inserted,
                    duplicateEvents,
                    conflictEvents,
                    rejected);
            return BatchIngestResult.success(inserted, duplicateEvents, rejected, conflictEvents);
        } catch (Exception exception) {
            Throwable cause = exception;
            while (cause.getCause() != null) cause = cause.getCause();
            log.error(
                    "Clinical batch persistence failed batchSize={} uniqueRows={} errorType={}"
                        + " sqlState={}",
                    records.size(),
                    factsToSave.size(),
                    cause.getClass().getSimpleName(),
                    cause instanceof java.sql.SQLException sql ? sql.getSQLState() : "unavailable");
            throw new IllegalStateException("Clinical batch persistence failed", exception);
        }
    }

    public void clearLookupCaches() {
        patientCache.clear();
        organismCache.clear();
        antibioticCache.clear();
    }

    private static void setNullableInt(PreparedStatement statement, int index, Integer value)
            throws java.sql.SQLException {
        if (value == null) statement.setNull(index, Types.INTEGER);
        else statement.setInt(index, value);
    }

    private int countFacts(String jobId) {
        Long count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM fact_amr WHERE job_id = ?", Long.class, jobId);
        return count == null ? 0 : count.intValue();
    }

    private int countConflicts(String jobId) {
        Long count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM fact_amr WHERE job_id = ? AND result_conflict",
                        Long.class,
                        jobId);
        return count == null ? 0 : count.intValue();
    }

    private int flattenCount(int[][] counts) {
        int total = 0;
        for (int[] batch : counts)
            for (int count : batch) {
                if (count > 0 || count == java.sql.Statement.SUCCESS_NO_INFO) total++;
            }
        return total;
    }

    private FactAmr mapToFact(CanonicalClinicalRecordDto dto, TaxonomySnapshot snapshot) {
        if (dto.getPatientId() == null || dto.getPatientId().isBlank()) {
            throw new IllegalArgumentException("Patient ID is required");
        }
        if (dto.getCultureOrderId() == null || dto.getCultureOrderId().isBlank()) {
            throw new IllegalArgumentException("Culture Order ID is required");
        }
        if (dto.getOrganism() == null || dto.getOrganism().isBlank()) {
            throw new IllegalArgumentException("Organism is required");
        }
        if (dto.getAntibiotic() == null || dto.getAntibiotic().isBlank()) {
            throw new IllegalArgumentException("Antibiotic is required");
        }

        // Patient
        String patId = dto.getPatientId().trim();
        DimPatient patient =
                patientCache.computeIfAbsent(
                        patId,
                        id ->
                                patientRepository
                                        .findById(id)
                                        .orElseGet(
                                                () -> {
                                                    String ag =
                                                            deriveAgeGroup(
                                                                    dto.getAgeGroup(),
                                                                    dto.getAge());
                                                    DimPatient p =
                                                            DimPatient.builder()
                                                                    .patientId(id)
                                                                    .ageGroup(ag)
                                                                    .gender(
                                                                            normalizeUnknown(
                                                                                    dto.getGender(),
                                                                                    "UNKNOWN"))
                                                                    .build();
                                                    return patientRepository.save(p);
                                                }));
        String incomingAgeGroup = deriveAgeGroup(dto.getAgeGroup(), dto.getAge());
        boolean hasIncomingAge = !"Unknown".equals(incomingAgeGroup);
        OffsetDateTime incomingAgeTime = dto.getAgeObservedAt();
        OffsetDateTime storedAgeTime = patient.getAgeObservedAt();
        boolean ageIsNewer =
                storedAgeTime == null && incomingAgeTime != null
                        || storedAgeTime != null
                                && incomingAgeTime != null
                                && incomingAgeTime.isAfter(storedAgeTime);
        boolean initialKnownAge =
                (patient.getAgeGroup() == null || "Unknown".equalsIgnoreCase(patient.getAgeGroup()))
                        && hasIncomingAge
                        && storedAgeTime == null
                        && incomingAgeTime == null;
        if (hasIncomingAge
                && (ageIsNewer || initialKnownAge)
                && (!incomingAgeGroup.equals(patient.getAgeGroup()) || ageIsNewer)) {
            patient.setAgeGroup(incomingAgeGroup);
            if (incomingAgeTime != null) patient.setAgeObservedAt(incomingAgeTime);
            patient = patientRepository.save(patient);
            patientCache.put(patId, patient);
        }
        String incomingGender = normalizeUnknown(dto.getGender(), "UNKNOWN");
        if (isUnknown(patient.getGender())
                && (!isUnknown(incomingGender)
                        || patient.getGender() != null && !"UNKNOWN".equals(patient.getGender()))) {
            patient.setGender(incomingGender);
            patient = patientRepository.save(patient);
            patientCache.put(patId, patient);
        }

        var pathogen = snapshot.pathogen(dto.getOrganism(), dto.getGenus(), dto.getFamily());
        String orgName = pathogen.species();
        DimOrganism organism = organismCache.computeIfAbsent(orgName.toLowerCase(Locale.ROOT),
                key -> organismRepository.findByOrganismNameIgnoreCase(orgName)
                        .orElseGet(() -> organismRepository.save(DimOrganism.builder()
                                .organismName(orgName).species(orgName).genus(pathogen.genus())
                                .family(pathogen.family()).build())));
        if (!Objects.equals(organism.getGenus(), pathogen.genus()) || !Objects.equals(organism.getFamily(), pathogen.family())) {
            organism.setGenus(pathogen.genus());
            organism.setFamily(pathogen.family());
            organism = organismRepository.save(organism);
            organismCache.put(orgName.toLowerCase(Locale.ROOT), organism);
        }
        var drug = snapshot.drug(dto.getAntibiotic(), dto.getAntibioticClass(), dto.getAwareClassification());
        String abxName = drug.name();
        DimAntibiotic antibiotic = antibioticCache.computeIfAbsent(abxName.toLowerCase(Locale.ROOT),
                key -> antibioticRepository.findByAntibioticNameIgnoreCase(abxName)
                        .orElseGet(() -> antibioticRepository.save(DimAntibiotic.builder()
                                .antibioticName(abxName).antibioticClass(drug.drugClass())
                                .awareClassification(drug.aware()).build())));
        if (!Objects.equals(antibiotic.getAntibioticClass(), drug.drugClass())
                || !Objects.equals(antibiotic.getAwareClassification(), drug.aware())) {
            antibiotic.setAntibioticClass(drug.drugClass());
            antibiotic.setAwareClassification(drug.aware());
            antibiotic = antibioticRepository.save(antibiotic);
            antibioticCache.put(abxName.toLowerCase(Locale.ROOT), antibiotic);
        }

        // Susceptibility & Ward
        SusceptibilityType susc = parseSusceptibility(dto.getSusceptibility());
        WardType ward = WardType.fromCanonical(dto.getWard());

        return FactAmr.builder()
                .jobId(
                        dto.getJobId() != null
                                ? dto.getJobId().trim()
                                : UUID.randomUUID().toString())
                .site(dto.getSite() != null ? dto.getSite().trim() : "Default")
                .cultureOrderId(dto.getCultureOrderId().trim())
                .patient(patient)
                .organism(organism)
                .antibiotic(antibiotic)
                .cultureDescription(dto.getCultureDescription())
                .ward(ward)
                .susceptibility(susc)
                .resultObservedAt(dto.getResultObservedAt())
                .resultIsPreliminary(dto.getResultIsPreliminary())
                .resultConflict(false)
                .resistantTimeToCulture(dto.getResistantTimeToCulture())
                .hadSameClassExposure(Boolean.TRUE.equals(dto.getHadSameClassExposure()))
                .minDaysSameClass(dto.getMinDaysSameClass())
                .hadDiffClassExposure(Boolean.TRUE.equals(dto.getHadDiffClassExposure()))
                .minDaysDiffClass(dto.getMinDaysDiffClass())
                .hadPriorSameOrganism(Boolean.TRUE.equals(dto.getHadPriorSameOrganism()))
                .minDaysPriorSameOrganism(dto.getMinDaysPriorSameOrganism())
                .hadPriorDiffOrganism(Boolean.TRUE.equals(dto.getHadPriorDiffOrganism()))
                .minDaysPriorDiffOrganism(dto.getMinDaysPriorDiffOrganism())
                .isActive(false)
                .loadedBy(
                        dto.getLoadedBy() != null ? dto.getLoadedBy().trim() : "ingestion-service")
                .loadedAt(OffsetDateTime.now())
                .build();
    }

    private SusceptibilityType parseSusceptibility(String val) {
        if (val == null || val.isBlank()) return null;
        String upper =
                val.trim().toUpperCase(Locale.ROOT).replace('-', ' ').replaceAll("\\s+", " ");
        return switch (upper) {
            case "S",
                    "SUSCEPTIBLE",
                    "SENSITIVE",
                    "SDD",
                    "SUSCEPTIBLE DOSE DEPENDENT" -> SusceptibilityType.Susceptible;
            case "I", "INTERMEDIATE" -> SusceptibilityType.Intermediate;
            case "R", "RESISTANT" -> SusceptibilityType.Resistant;
            default -> null;
        };
    }

    private String normalizeUnknown(String value, String defaultValue) {
        if (value == null || value.isBlank() || "unknown".equalsIgnoreCase(value.trim()))
            return defaultValue;
        return value.trim();
    }

    private boolean isUnknown(String value) {
        return value == null || value.isBlank() || "unknown".equalsIgnoreCase(value.trim());
    }

    private String deriveAgeGroup(String ageGroup, Integer age) {
        String normalized =
                com.analytical.ehr.util.ClinicalAgeGroupNormalizer.normalize(ageGroup, age);
        return normalized == null ? "Unknown" : normalized;
    }
}
