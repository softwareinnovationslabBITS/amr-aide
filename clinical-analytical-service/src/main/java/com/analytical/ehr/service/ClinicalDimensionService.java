package com.analytical.ehr.service;

import com.analytical.ehr.taxonomy.TaxonomyStore;
import com.analytical.ehr.entity.DimAntibiotic;
import com.analytical.ehr.entity.DimOrganism;
import com.analytical.ehr.entity.DimPatient;
import com.analytical.ehr.repository.DimAntibioticRepository;
import com.analytical.ehr.repository.DimOrganismRepository;
import com.analytical.ehr.repository.DimPatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static com.analytical.ehr.service.ClinicalCsvSupport.*;

@Service
@RequiredArgsConstructor
class ClinicalDimensionService {
    private final TaxonomyStore taxonomy;
    private final DimPatientRepository dimPatientRepository;
    private final DimOrganismRepository dimOrganismRepository;
    private final DimAntibioticRepository dimAntibioticRepository;

    DimPatient resolvePatient(String patientId,
                                      EhrDemographicsData demographicsData,
                                      OffsetDateTime encounterAt,
                                      Map<String, DimPatient> cache,
                                      Map<String, Boolean> persistedCache,
                                      Map<String, DimPatient> dirtyPatients) {
        DimPatient patient = cache.get(patientId);
        boolean persisted = Boolean.TRUE.equals(persistedCache.get(patientId));
        if (patient == null) {
            Optional<DimPatient> existing = dimPatientRepository.findById(patientId);
            patient = existing.orElseGet(() -> DimPatient.builder().patientId(patientId).build());
            persisted = existing.isPresent();
            cache.put(patientId, patient);
            persistedCache.put(patientId, persisted);
        }

        boolean changed = false;

        if (demographicsData != null) {
            boolean ageIsNewer = patient.getAgeObservedAt() == null && encounterAt != null
                    || patient.getAgeObservedAt() != null && encounterAt != null && encounterAt.isAfter(patient.getAgeObservedAt());
            boolean initialKnownAge = (isBlank(patient.getAgeGroup()) || "unknown".equalsIgnoreCase(patient.getAgeGroup()))
                    && encounterAt == null;
            if (!isBlank(demographicsData.ageGroup) && (ageIsNewer || initialKnownAge)
                    && (!demographicsData.ageGroup.equals(patient.getAgeGroup()) || ageIsNewer)) {
                patient.setAgeGroup(demographicsData.ageGroup);
                if (encounterAt != null) patient.setAgeObservedAt(encounterAt);
                changed = true;
            }
            if (demographicsData.gender != null && !demographicsData.gender.equals(patient.getGender())) {
                patient.setGender(demographicsData.gender);
                changed = true;
            }
        }

        if (changed || !persisted) {
            dirtyPatients.put(patientId, patient);
            persistedCache.put(patientId, Boolean.TRUE);
        }
        return patient;
    }

    DimOrganism getOrCreateOrganism(String organismName, Map<String, DimOrganism> cache) {
        var mapped = taxonomy.snapshot().pathogen(organismName);
        String species = mapped.species();
        String genus = mapped.genus();
        String family = mapped.family();
        String key = normalize(species);
        DimOrganism cached = cache.get(key);
        if (cached != null) {
            return cached;
        }

        DimOrganism organism = dimOrganismRepository.findByOrganismNameIgnoreCase(species)
                .orElseGet(() -> DimOrganism.builder().organismName(species).species(species).genus(genus).family(family).build());

        boolean changed = false;
        if (!species.equals(organism.getSpecies())) {
            organism.setSpecies(species);
            changed = true;
        }
        if (!genus.equals(organism.getGenus())) {
            organism.setGenus(genus);
            changed = true;
        }
        if (!family.equals(organism.getFamily())) {
            organism.setFamily(family);
            changed = true;
        }
        if (organism.getOrganismId() == null || changed) {
            organism = dimOrganismRepository.save(organism);
        }
        cache.put(key, organism);
        return organism;
    }

    DimAntibiotic getOrCreateAntibiotic(String antibioticName, Map<String, DimAntibiotic> cache) {
        var mapped = taxonomy.snapshot().drug(antibioticName);
        String canonicalName = mapped.name();
        String antibioticClass = mapped.drugClass();
        String awareClassification = mapped.aware();
        String key = normalize(canonicalName);
        DimAntibiotic cached = cache.get(key);
        if (cached != null) {
            return cached;
        }

        DimAntibiotic antibiotic = dimAntibioticRepository.findByAntibioticNameIgnoreCase(canonicalName)
                .orElseGet(() -> DimAntibiotic.builder().antibioticName(canonicalName).build());

        boolean changed = false;
        String currentClass = antibiotic.getAntibioticClass();
        if (!antibioticClass.equals(currentClass)) {
            antibiotic.setAntibioticClass(antibioticClass);
            changed = true;
        }
        if (!awareClassification.equalsIgnoreCase(antibiotic.getAwareClassification())) {
            antibiotic.setAwareClassification(awareClassification);
            changed = true;
        }
        if (antibiotic.getAntibioticId() == null || changed) {
            antibiotic = dimAntibioticRepository.save(antibiotic);
        }
        cache.put(key, antibiotic);
        return antibiotic;
    }
}
