package com.analytical.amr.service;

import com.analytical.amr.taxonomy.TaxonomySnapshot;
import com.analytical.amr.taxonomy.TaxonomyStore;
import com.analytical.amr.dto.ingest.BatchIngestResult;
import com.analytical.amr.dto.ingest.CanonicalAntibioticResultDto;
import com.analytical.amr.dto.ingest.CanonicalGeneDto;
import com.analytical.amr.dto.ingest.CanonicalSurveillanceRecordDto;
import com.analytical.amr.entity.*;
import com.analytical.amr.entity.AntibioticResult.Interpretation;
import com.analytical.amr.entity.Isolate.Gender;
import com.analytical.amr.entity.Isolate.PatientType;
import com.analytical.amr.util.AmrIngestionConstants;
import com.analytical.amr.util.BoundedLookupCache;
import com.analytical.amr.util.CSVParserUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Service to persist canonical surveillance records in bulk.
 * Free from any CSV, Excel, or file-specific mapping logic.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SurveillanceBatchIngestService {

    private final TaxonomyStore taxonomy;
    private final CountryService countryService;
    private final StateService stateService;
    private final PathogenService pathogenService;
    private final PhenotypeService phenotypeService;
    private final AgeGroupService ageGroupService;
    private final LuSpecialtyService luSpecialtyService;
    private final LuSourceService luSourceService;
    private final DrugService drugService;
    private final GeneService geneService;
    private final IsolateService isolateService;

    private final Map<String, Country> countryCache = BoundedLookupCache.create(AmrIngestionConstants.Parsing.COUNTRY_LOOKUP_CACHE_MAX_ENTRIES);
    private final Map<String, State> stateCache = BoundedLookupCache.create(AmrIngestionConstants.Parsing.STATE_LOOKUP_CACHE_MAX_ENTRIES);
    private final Map<String, Pathogen> pathogenCache = BoundedLookupCache.create(AmrIngestionConstants.Parsing.PATHOGEN_LOOKUP_CACHE_MAX_ENTRIES);
    private final Map<String, Phenotype> phenotypeCache = BoundedLookupCache.create(AmrIngestionConstants.Parsing.PHENOTYPE_LOOKUP_CACHE_MAX_ENTRIES);
    private final Map<String, AgeGroup> ageGroupCache = BoundedLookupCache.create(AmrIngestionConstants.Parsing.AGE_GROUP_LOOKUP_CACHE_MAX_ENTRIES);
    private final Map<String, LuSpecialty> specialtyCache = BoundedLookupCache.create(AmrIngestionConstants.Parsing.SPECIALTY_LOOKUP_CACHE_MAX_ENTRIES);
    private final Map<String, LuSource> sourceCache = BoundedLookupCache.create(AmrIngestionConstants.Parsing.SOURCE_LOOKUP_CACHE_MAX_ENTRIES);
    private final Map<String, Drug> drugCache = BoundedLookupCache.create(AmrIngestionConstants.Parsing.DRUG_LOOKUP_CACHE_MAX_ENTRIES);
    private final Map<String, Gene> geneCache = BoundedLookupCache.create(AmrIngestionConstants.Parsing.GENE_LOOKUP_CACHE_MAX_ENTRIES);

    @org.springframework.transaction.annotation.Transactional
    public BatchIngestResult ingestBatch(List<CanonicalSurveillanceRecordDto> records) {
        if (records == null || records.isEmpty()) {
            return BatchIngestResult.success(0, 0, 0);
        }

        var snapshot = taxonomy.snapshot();
        List<Isolate> isolatesToSave = new ArrayList<>(records.size());
        int parseErrors = 0;

        for (CanonicalSurveillanceRecordDto dto : records) {
            try {
                Isolate isolate = mapToEntity(dto, snapshot);
                isolatesToSave.add(isolate);
            } catch (Exception ex) {
                log.warn("Failed to map canonical surveillance record isolateId={}: {}", dto.getIsolateId(), ex.getMessage());
                parseErrors++;
            }
        }

        IsolateService.BatchSaveOutcome outcome = isolateService.saveIsolatesBatch(isolatesToSave);
        return BatchIngestResult.success(outcome.getInserted(), outcome.getDuplicates(), outcome.getFailed() + parseErrors);
    }

    public void clearLookupCaches() {
        countryCache.clear();
        stateCache.clear();
        pathogenCache.clear();
        phenotypeCache.clear();
        ageGroupCache.clear();
        specialtyCache.clear();
        sourceCache.clear();
        drugCache.clear();
        geneCache.clear();
    }

    private Isolate mapToEntity(CanonicalSurveillanceRecordDto dto, TaxonomySnapshot snapshot) {
        if (dto.getIsolateId() == null || dto.getIsolateId().isBlank()) {
            throw new IllegalArgumentException("Isolate ID must not be blank");
        }
        if (dto.getCountry() == null || dto.getCountry().isBlank()) {
            throw new IllegalArgumentException("Country must not be blank");
        }
        if (dto.getSpecies() == null || dto.getSpecies().isBlank()) {
            throw new IllegalArgumentException("Species must not be blank");
        }
        if (dto.getYear() == null) {
            throw new IllegalArgumentException("Year must not be null");
        }

        Isolate isolate = new Isolate();
        isolate.setCsvIsolateId(dto.getIsolateId().trim());
        isolate.setYear(dto.getYear());
        isolate.setSourceUploadId(dto.getSourceUploadId() != null ? dto.getSourceUploadId() : UUID.randomUUID());
        isolate.setCreatedBy(dto.getCreatedBy() != null ? dto.getCreatedBy() : "ingestion-service");
        isolate.setUpdatedBy(dto.getCreatedBy() != null ? dto.getCreatedBy() : "ingestion-service");
        isolate.setStudy(dto.getStudy());
        isolate.setIsActive(false);

        // Country
        String countryName = dto.getCountry().trim();
        Country country = CSVParserUtil.getOrCreate(countryName.toLowerCase(Locale.ROOT), countryCache,
                k -> countryService.findByNameIgnoreCase(k),
                k -> {
                    Country c = new Country();
                    c.setName(countryName);
                    return c;
                },
                countryService::saveCountry);
        isolate.setCountry(country);

        // State
        if (dto.getState() != null && !dto.getState().isBlank()) {
            String stateName = dto.getState().trim();
            State state = CSVParserUtil.getOrCreate(stateName.toLowerCase(Locale.ROOT), stateCache,
                    k -> stateService.findByNameIgnoreCase(k),
                    k -> {
                        State s = new State();
                        s.setName(stateName);
                        s.setCountry(country);
                        return s;
                    },
                    stateService::saveState);
            isolate.setState(state);
        }

        // Pathogen
        var pathogenMapping = snapshot.pathogen(dto.getSpecies(), dto.getGenus(), dto.getFamily());
        String species = pathogenMapping.species();
        String genus = pathogenMapping.genus();
        String family = pathogenMapping.family();
        Pathogen pathogen = CSVParserUtil.getOrCreate(species.toLowerCase(Locale.ROOT), pathogenCache,
                k -> pathogenService.findBySpeciesIgnoreCase(k),
                k -> {
                    Pathogen p = new Pathogen();
                    p.setSpecies(species);
                    p.setGenus(genus);
                    p.setFamily(family);
                    return p;
                },
                pathogenService::savePathogen);
        if (!Objects.equals(pathogen.getGenus(), genus) || !Objects.equals(pathogen.getFamily(), family)) {
            pathogen.setGenus(genus);
            pathogen.setFamily(family);
            pathogen = pathogenService.savePathogen(pathogen);
            pathogenCache.put(species.toLowerCase(Locale.ROOT), pathogen);
        }
        isolate.setPathogen(pathogen);

        // Gender
        isolate.setGender(parseGender(dto.getGender()));

        // Patient Type
        isolate.setPatientType(parsePatientType(dto.getPatientType()));

        // Age Group
        String ageGroupName = dto.getAgeGroup();
        if ((ageGroupName == null || ageGroupName.isBlank()) && dto.getAge() != null) {
            ageGroupName = deriveAgeGroup(dto.getAge());
        }
        if (ageGroupName != null && !ageGroupName.isBlank()) {
            String agName = ageGroupName.trim();
            AgeGroup ageGroup = CSVParserUtil.getOrCreate(agName.toLowerCase(Locale.ROOT), ageGroupCache,
                    k -> ageGroupService.findByAgeGroupIgnoreCase(k),
                    k -> {
                        AgeGroup ag = new AgeGroup();
                        ag.setAgeGroup(agName);
                        return ag;
                    },
                    ageGroupService::saveAgeGroup);
            isolate.setAgeGroup(ageGroup);
        }

        // Specialty
        if (dto.getSpecialty() != null && !dto.getSpecialty().isBlank()) {
            String specName = dto.getSpecialty().trim();
            LuSpecialty spec = CSVParserUtil.getOrCreate(specName.toLowerCase(Locale.ROOT), specialtyCache,
                    k -> luSpecialtyService.findByNameIgnoreCase(k),
                    k -> {
                        LuSpecialty s = new LuSpecialty();
                        s.setName(specName);
                        return s;
                    },
                    luSpecialtyService::saveSpecialty);
            isolate.setSpecialty(spec);
        }

        // Source
        if (dto.getSource() != null && !dto.getSource().isBlank()) {
            String srcName = dto.getSource().trim();
            LuSource src = CSVParserUtil.getOrCreate(srcName.toLowerCase(Locale.ROOT), sourceCache,
                    k -> luSourceService.findByNameIgnoreCase(k),
                    k -> {
                        LuSource s = new LuSource();
                        s.setName(srcName);
                        return s;
                    },
                    luSourceService::saveSource);
            isolate.setSource(src);
        }

        // Phenotype
        if (dto.getPhenotype() != null && !dto.getPhenotype().isBlank()) {
            String phenoName = dto.getPhenotype().trim();
            Phenotype phenotype = CSVParserUtil.getOrCreate(phenoName.toLowerCase(Locale.ROOT), phenotypeCache,
                    k -> phenotypeService.findByNameIgnoreCase(k),
                    k -> {
                        Phenotype p = new Phenotype();
                        p.setName(phenoName);
                        return p;
                    },
                    phenotypeService::savePhenotype);
            isolate.setPhenotype(phenotype);
        }

        // Antibiotic results
        if (dto.getResults() != null) {
            List<AntibioticResult> results = new ArrayList<>();
            for (CanonicalAntibioticResultDto rDto : dto.getResults()) {
                if (rDto.getAntibiotic() == null || rDto.getAntibiotic().isBlank()) continue;
                var mappedDrug = snapshot.drug(rDto.getAntibiotic(), rDto.getAntibioticClass(), rDto.getAwareClassification());
                String drugName = mappedDrug.name();
                Drug drug = CSVParserUtil.getOrCreate(drugName.toLowerCase(Locale.ROOT), drugCache,
                        k -> drugService.findByNameIgnoreCase(k),
                        k -> {
                            Drug d = new Drug();
                            d.setName(drugName);
                            d.setDrugClass(mappedDrug.drugClass());
                            d.setAwareCategory(mappedDrug.aware());
                            return d;
                        },
                        drugService::saveDrug);
                boolean metadataChanged = false;
                if (!Objects.equals(drug.getDrugClass(), mappedDrug.drugClass())) {
                    String value = mappedDrug.drugClass();
                    if (!Objects.equals(drug.getDrugClass(), value)) {
                        drug.setDrugClass(value);
                        metadataChanged = true;
                    }
                }
                if (!Objects.equals(drug.getAwareCategory(), mappedDrug.aware())) {
                    String value = mappedDrug.aware();
                    if (!Objects.equals(drug.getAwareCategory(), value)) {
                        drug.setAwareCategory(value);
                        metadataChanged = true;
                    }
                }
                if (metadataChanged && drug.getDrugId() != null) {
                    drug = drugService.saveDrug(drug);
                    drugCache.put(drugName.toLowerCase(Locale.ROOT), drug);
                }

                AntibioticResult res = new AntibioticResult();
                res.setIsolate(isolate);
                res.setDrug(drug);
                res.setYear(isolate.getYear());
                res.setMicText(rDto.getMic() != null ? rDto.getMic().trim() : null);
                try {
                    if (rDto.getMic() != null && !rDto.getMic().isBlank()) {
                        String clean = rDto.getMic().replaceAll("[^0-9.]", "");
                        if (!clean.isEmpty()) res.setMicValue(Double.parseDouble(clean));
                    }
                } catch (Exception ignored) {}
                Interpretation interp = parseInterpretation(rDto.getInterpretation());
                if (interp != null) {
                    res.setInterpretation(interp);
                }
                results.add(res);
            }
            isolate.setAntibioticResults(results);
        }

        // Genes
        if (dto.getGenes() != null) {
            List<IsolateGene> genes = new ArrayList<>();
            for (CanonicalGeneDto gDto : dto.getGenes()) {
                if (gDto.getGeneName() == null || gDto.getGeneName().isBlank()) continue;
                String gName = gDto.getGeneName().trim();
                Gene gene = CSVParserUtil.getOrCreate(gName.toLowerCase(Locale.ROOT), geneCache,
                        k -> geneService.findByNameIgnoreCase(k),
                        k -> {
                            Gene g = new Gene();
                            g.setName(gName);
                            return g;
                        },
                        geneService::saveGene);

                IsolateGene ig = new IsolateGene();
                ig.setIsolate(isolate);
                ig.setGene(gene);
                ig.setYear(isolate.getYear());
                ig.setDetected(gDto.getPresent() != null ? gDto.getPresent() : true);
                genes.add(ig);
            }
            isolate.setIsolateGenes(genes);
        }

        return isolate;
    }

    private Gender parseGender(String val) {
        if (val == null || val.isBlank()) return Gender.UNKNOWN;
        String upper = val.trim().toUpperCase(Locale.ROOT);
        if (upper.startsWith("M")) return Gender.MALE;
        if (upper.startsWith("F")) return Gender.FEMALE;
        if (upper.startsWith("O")) return Gender.OTHER;
        return Gender.UNKNOWN;
    }

    private PatientType parsePatientType(String val) {
        if (val == null || val.isBlank()) return PatientType.UNKNOWN;
        String upper = val.trim().toUpperCase(Locale.ROOT);
        if (upper.contains("IN")) return PatientType.INPATIENT;
        if (upper.contains("OUT")) return PatientType.OUTPATIENT;
        return PatientType.UNKNOWN;
    }

    private Interpretation parseInterpretation(String val) {
        if (val == null || val.isBlank()) return null;
        String upper = val.trim().toUpperCase(Locale.ROOT).replace('-', ' ').replaceAll("\\s+", " ");
        return switch (upper) {
            case "R", "RESISTANT" -> Interpretation.RESISTANT;
            case "I", "INTERMEDIATE" -> Interpretation.INTERMEDIATE;
            case "S", "SUSCEPTIBLE", "SENSITIVE", "SDD", "SUSCEPTIBLE DOSE DEPENDENT" -> Interpretation.SUSCEPTIBLE;
            default -> throw new IllegalArgumentException("Unrecognized AST interpretation: " + val);
        };
    }

    private String deriveAgeGroup(int age) {
        if (age < 18) return "0-18";
        if (age <= 64) return "19-64";
        return "65+";
    }
}
