package com.analytical.ehr.service;

import com.analytical.ehr.dto.ingest.BatchIngestResult;
import com.analytical.ehr.dto.ingest.CanonicalClinicalRecordDto;
import com.analytical.ehr.entity.*;
import com.analytical.ehr.repository.DimAntibioticRepository;
import com.analytical.ehr.repository.DimOrganismRepository;
import com.analytical.ehr.repository.DimPatientRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ParameterizedPreparedStatementSetter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.util.*;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClinicalBatchIngestServiceTest {

    @Mock
    private DimPatientRepository patientRepository;

    @Mock
    private DimOrganismRepository organismRepository;

    @Mock
    private DimAntibioticRepository antibioticRepository;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private TransactionStatus transactionStatus;

    private ClinicalBatchIngestService ingestService;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(organismRepository.save(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(call -> call.getArgument(0));
        org.mockito.Mockito.lenient().when(antibioticRepository.save(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(call -> call.getArgument(0));
        ingestService = new ClinicalBatchIngestService(
                patientRepository,
                organismRepository,
                antibioticRepository,
                jdbcTemplate,
                transactionManager, org.mockito.Mockito.mock(jakarta.persistence.EntityManager.class), taxonomyStore(), 10, 10, 10
        );
    }

    @Test
    @DisplayName("Empty or null records list returns zero counts without throwing")
    void testEmptyBatch() {
        BatchIngestResult res1 = ingestService.ingestBatch(null);
        assertEquals(0, res1.getInserted());
        assertEquals(0, res1.getDuplicates());
        assertEquals(0, res1.getRejected());

        BatchIngestResult res2 = ingestService.ingestBatch(Collections.emptyList());
        assertEquals(0, res2.getInserted());
        assertEquals(0, res2.getDuplicates());
        assertEquals(0, res2.getRejected());
    }

    @Test
    @DisplayName("In-batch duplicate records for the same culture order and antibiotic are deduplicated")
    void testInBatchDeduplication() {
        when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);

        DimPatient patient = DimPatient.builder().patientId("P100").build();
        when(patientRepository.findById("P100")).thenReturn(Optional.of(patient));

        DimOrganism organism = DimOrganism.builder().organismId(1).organismName("Escherichia coli").build();
        when(organismRepository.findByOrganismNameIgnoreCase("Escherichia coli")).thenReturn(Optional.of(organism));

        DimAntibiotic antibiotic = DimAntibiotic.builder().antibioticId(1).antibioticName("Amikacin").build();
        when(antibioticRepository.findByAntibioticNameIgnoreCase("Amikacin")).thenReturn(Optional.of(antibiotic));

        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L, 0L, 0L, 1L);
        when(jdbcTemplate.batchUpdate(anyString(), anyCollection(), anyInt(),
                org.mockito.ArgumentMatchers.<ParameterizedPreparedStatementSetter<FactAmr>>any()))
                .thenReturn(new int[][]{{1}});

        CanonicalClinicalRecordDto record1 = CanonicalClinicalRecordDto.builder()
                .jobId("job-123")
                .cultureOrderId("ORD-001")
                .patientId("P100")
                .organism("Escherichia coli")
                .antibiotic("Amikacin")
                .susceptibility("Susceptible")
                .ward("IP")
                .build();

        // Exact duplicate within the same batch
        CanonicalClinicalRecordDto record2 = CanonicalClinicalRecordDto.builder()
                .jobId("job-123")
                .cultureOrderId("ORD-001")
                .patientId("P100")
                .organism("Escherichia coli")
                .antibiotic("Amikacin")
                .susceptibility("Susceptible")
                .ward("IP")
                .build();

        BatchIngestResult result = ingestService.ingestBatch(List.of(record1, record2));

        assertNotNull(result);
        assertEquals(1, result.getInserted());
        assertEquals(1, result.getDuplicates());
        assertEquals(0, result.getRejected());
        verify(jdbcTemplate, times(1)).batchUpdate(anyString(), anyCollection(), anyInt(),
                org.mockito.ArgumentMatchers.<ParameterizedPreparedStatementSetter<FactAmr>>any());
    }

    @Test
    void keepsOneFactAndMarksUnresolvedRepeatedAstAsConflict() {
        prepareExistingDimensions(DimPatient.builder().patientId("P100").ageGroup("19-64").build());
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L, 0L, 1L, 1L);
        when(jdbcTemplate.batchUpdate(anyString(), anyCollection(), anyInt(),
                org.mockito.ArgumentMatchers.<ParameterizedPreparedStatementSetter<FactAmr>>any()))
                .thenReturn(new int[][]{{1}});

        BatchIngestResult result = ingestService.ingestBatch(List.of(record("Resistant"), record("Susceptible")));

        ArgumentCaptor<Collection<FactAmr>> facts = ArgumentCaptor.forClass(Collection.class);
        verify(jdbcTemplate).batchUpdate(anyString(), facts.capture(), anyInt(),
                org.mockito.ArgumentMatchers.<ParameterizedPreparedStatementSetter<FactAmr>>any());
        FactAmr stored = facts.getValue().iterator().next();
        assertNull(stored.getSusceptibility());
        assertTrue(stored.getResultConflict());
        assertEquals(1, result.getInserted());
        assertEquals(0, result.getDuplicates());
        assertEquals(1, result.getRejected());
        assertEquals(1, result.getConflicted());
    }

    @Test
    void knownFinalReadingWinsOverPreliminaryReading() {
        prepareExistingDimensions(DimPatient.builder().patientId("P100").ageGroup("19-64").build());
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L, 0L, 0L, 1L);
        when(jdbcTemplate.batchUpdate(anyString(), anyCollection(), anyInt(),
                org.mockito.ArgumentMatchers.<ParameterizedPreparedStatementSetter<FactAmr>>any()))
                .thenReturn(new int[][]{{1}});
        CanonicalClinicalRecordDto preliminary = record("Resistant");
        preliminary.setResultIsPreliminary(true);
        CanonicalClinicalRecordDto finalResult = record("Susceptible");
        finalResult.setResultIsPreliminary(false);

        BatchIngestResult result = ingestService.ingestBatch(List.of(preliminary, finalResult));

        ArgumentCaptor<Collection<FactAmr>> facts = ArgumentCaptor.forClass(Collection.class);
        verify(jdbcTemplate).batchUpdate(anyString(), facts.capture(), anyInt(),
                org.mockito.ArgumentMatchers.<ParameterizedPreparedStatementSetter<FactAmr>>any());
        FactAmr stored = facts.getValue().iterator().next();
        assertEquals(SusceptibilityType.Susceptible, stored.getSusceptibility());
        assertFalse(stored.getResultConflict());
        assertEquals(Boolean.FALSE, stored.getResultIsPreliminary());
        assertEquals(0, result.getConflicted());
        assertEquals(1, result.getDuplicates());
    }

    @Test
    void fillsPreviouslyUnknownGenderFromLaterKnownContext() {
        DimPatient patient = DimPatient.builder().patientId("P100").gender("UNKNOWN").build();
        prepareExistingDimensions(patient);
        when(patientRepository.save(any(DimPatient.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L, 0L, 0L, 1L);
        when(jdbcTemplate.batchUpdate(anyString(), anyCollection(), anyInt(),
                org.mockito.ArgumentMatchers.<ParameterizedPreparedStatementSetter<FactAmr>>any()))
                .thenReturn(new int[][]{{1}});
        CanonicalClinicalRecordDto known = record("Resistant");
        known.setGender("FEMALE");

        ingestService.ingestBatch(List.of(known));

        assertEquals("FEMALE", patient.getGender());
        verify(patientRepository).save(patient);
    }

    @Test
    void doesNotReplacePatientAgeWithAnOlderEncounter() {
        DimPatient patient = DimPatient.builder().patientId("P100").ageGroup("65+")
                .ageObservedAt(OffsetDateTime.parse("2024-01-01T00:00:00Z")).build();
        prepareExistingDimensions(patient);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L, 0L, 0L, 1L);
        when(jdbcTemplate.batchUpdate(anyString(), anyCollection(), anyInt(),
                org.mockito.ArgumentMatchers.<ParameterizedPreparedStatementSetter<FactAmr>>any()))
                .thenReturn(new int[][]{{1}});
        CanonicalClinicalRecordDto older = record("Resistant");
        older.setAgeGroup("19-64");
        older.setAgeObservedAt(OffsetDateTime.parse("2023-01-01T00:00:00Z"));

        ingestService.ingestBatch(List.of(older));

        assertEquals("65+", patient.getAgeGroup());
        verify(patientRepository, never()).save(patient);
    }

    @Test
    void updatesPatientAgeOnlyFromANewerEncounter() {
        DimPatient patient = DimPatient.builder().patientId("P100").ageGroup("19-64")
                .ageObservedAt(OffsetDateTime.parse("2023-01-01T00:00:00Z")).build();
        prepareExistingDimensions(patient);
        when(patientRepository.save(any(DimPatient.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L, 0L, 0L, 1L);
        when(jdbcTemplate.batchUpdate(anyString(), anyCollection(), anyInt(),
                org.mockito.ArgumentMatchers.<ParameterizedPreparedStatementSetter<FactAmr>>any()))
                .thenReturn(new int[][]{{1}});
        CanonicalClinicalRecordDto newer = record("Resistant");
        newer.setAgeGroup("65+");
        newer.setAgeObservedAt(OffsetDateTime.parse("2025-01-01T00:00:00Z"));

        ingestService.ingestBatch(List.of(newer));

        assertEquals("65+", patient.getAgeGroup());
        assertEquals(OffsetDateTime.parse("2025-01-01T00:00:00Z"), patient.getAgeObservedAt());
        verify(patientRepository).save(patient);
    }

    private void prepareExistingDimensions(DimPatient patient) {
        when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
        when(patientRepository.findById("P100")).thenReturn(Optional.of(patient));
        DimOrganism organism = DimOrganism.builder().organismId(1).organismName("Escherichia coli").build();
        when(organismRepository.findByOrganismNameIgnoreCase("Escherichia coli")).thenReturn(Optional.of(organism));
        DimAntibiotic antibiotic = DimAntibiotic.builder().antibioticId(1).antibioticName("Amikacin").build();
        when(antibioticRepository.findByAntibioticNameIgnoreCase("Amikacin")).thenReturn(Optional.of(antibiotic));
    }

    private CanonicalClinicalRecordDto record(String susceptibility) {
        return CanonicalClinicalRecordDto.builder().jobId("job-123").cultureOrderId("ORD-001").patientId("P100")
                .organism("Escherichia coli").antibiotic("Amikacin").susceptibility(susceptibility).build();
    }
    private static com.analytical.ehr.taxonomy.TaxonomyStore taxonomyStore() {
        var client = org.mockito.Mockito.mock(com.analytical.ehr.taxonomy.TaxonomyStore.class);
        org.mockito.Mockito.lenient().when(client.snapshot()).thenReturn(new com.analytical.ehr.taxonomy.TaxonomySnapshot(
                java.util.List.of(), java.util.List.of()));
        return client;
    }
    @Test
    void missingTaxonomyDoesNotRejectSourceRowsAsInvalidData() {
        var taxonomy = (com.analytical.ehr.taxonomy.TaxonomyStore)
                org.springframework.test.util.ReflectionTestUtils.getField(ingestService, "taxonomy");
        org.mockito.Mockito.when(taxonomy.snapshot()).thenThrow(new IllegalStateException("Unavailable"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> ingestService.ingestBatch(java.util.List.of(new CanonicalClinicalRecordDto())));
        org.mockito.Mockito.verifyNoInteractions(jdbcTemplate, patientRepository, organismRepository, antibioticRepository);
    }
}
