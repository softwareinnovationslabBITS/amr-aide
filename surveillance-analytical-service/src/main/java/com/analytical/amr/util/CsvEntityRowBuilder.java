package com.analytical.amr.util;

import com.analytical.amr.taxonomy.TaxonomySnapshot;
import com.analytical.amr.entity.AgeGroup;
import com.analytical.amr.entity.AntibioticResult;
import com.analytical.amr.entity.AntibioticResult.Interpretation;
import com.analytical.amr.entity.Country;
import com.analytical.amr.entity.Drug;
import com.analytical.amr.entity.Gene;
import com.analytical.amr.entity.Isolate;
import com.analytical.amr.entity.Isolate.Gender;
import com.analytical.amr.entity.Isolate.PatientType;
import com.analytical.amr.entity.IsolateGene;
import com.analytical.amr.entity.LuSource;
import com.analytical.amr.entity.LuSpecialty;
import com.analytical.amr.entity.Pathogen;
import com.analytical.amr.entity.Phenotype;
import com.analytical.amr.entity.State;
import com.analytical.amr.service.AgeGroupService;
import com.analytical.amr.service.CountryService;
import com.analytical.amr.service.DrugService;
import com.analytical.amr.service.GeneService;
import com.analytical.amr.service.LuSourceService;
import com.analytical.amr.service.LuSpecialtyService;
import com.analytical.amr.service.PathogenService;
import com.analytical.amr.service.PhenotypeService;
import com.analytical.amr.service.StateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Builds an AMR entity row from CSV values, field mappings, and reference caches.
 */
public class CsvEntityRowBuilder {
    private static final Logger logger = LoggerFactory.getLogger(CsvEntityRowBuilder.class);

    private final TaxonomySnapshot taxonomy;
    private final String[] row;
    private final String[] header;
    private final Map<String, Integer> mappedFieldIndexes;
    private final List<int[]> antibioticPairs;
    private final int geneStart;
    private final int geneEndExclusive;
    private final UUID sourceUploadId;
    private final String uploadUser;
    private final CountryService countryService;
    private final StateService stateService;
    private final PathogenService pathogenService;
    private final PhenotypeService phenotypeService;
    private final AgeGroupService ageGroupService;
    private final LuSpecialtyService luSpecialtyService;
    private final LuSourceService luSourceService;
    private final DrugService drugService;
    private final GeneService geneService;
    private final Map<String, Country> countryCache;
    private final Map<String, State> stateCache;
    private final Map<String, Pathogen> pathogenCache;
    private final Map<String, Phenotype> phenotypeCache;
    private final Map<String, AgeGroup> ageGroupCache;
    private final Map<String, LuSpecialty> specialtyCache;
    private final Map<String, LuSource> sourceCache;
    private final Map<String, Drug> drugCache;
    private final Map<String, Gene> geneCache;

    public CsvEntityRowBuilder(
            TaxonomySnapshot taxonomy,
            String[] row,
            String[] header,
            Map<String, Integer> mappedFieldIndexes,
            List<int[]> antibioticPairs,
            int geneStart,
            int geneEndExclusive,
            UUID sourceUploadId,
            String uploadUser,
            CountryService countryService,
            StateService stateService,
            PathogenService pathogenService,
            PhenotypeService phenotypeService,
            AgeGroupService ageGroupService,
            LuSpecialtyService luSpecialtyService,
            LuSourceService luSourceService,
            DrugService drugService,
            GeneService geneService,
            Map<String, Country> countryCache,
            Map<String, State> stateCache,
            Map<String, Pathogen> pathogenCache,
            Map<String, Phenotype> phenotypeCache,
            Map<String, AgeGroup> ageGroupCache,
            Map<String, LuSpecialty> specialtyCache,
            Map<String, LuSource> sourceCache,
            Map<String, Drug> drugCache,
            Map<String, Gene> geneCache) {
        this.taxonomy = taxonomy;
        this.row = row;
        this.header = header;
        this.mappedFieldIndexes = mappedFieldIndexes;
        this.antibioticPairs = antibioticPairs;
        this.geneStart = geneStart;
        this.geneEndExclusive = geneEndExclusive;
        this.sourceUploadId = sourceUploadId;
        this.uploadUser = uploadUser;
        this.countryService = countryService;
        this.stateService = stateService;
        this.pathogenService = pathogenService;
        this.phenotypeService = phenotypeService;
        this.ageGroupService = ageGroupService;
        this.luSpecialtyService = luSpecialtyService;
        this.luSourceService = luSourceService;
        this.drugService = drugService;
        this.geneService = geneService;
        this.countryCache = countryCache;
        this.stateCache = stateCache;
        this.pathogenCache = pathogenCache;
        this.phenotypeCache = phenotypeCache;
        this.ageGroupCache = ageGroupCache;
        this.specialtyCache = specialtyCache;
        this.sourceCache = sourceCache;
        this.drugCache = drugCache;
        this.geneCache = geneCache;
    }

    public CsvEntityRow build() throws Exception {
        Integer isolateIdIdx = getMappedIndex("isolateId");
        Integer studyIdx = getMappedIndex("study");
        Integer speciesIdx = getMappedIndex("species");
        Integer familyIdx = getMappedIndex("family");
        Integer countryIdx = getMappedIndex("country");
        Integer stateIdx = getMappedIndex("state");
        Integer genderIdx = getMappedIndex("gender");
        Integer ageGroupIdx = getMappedIndex("ageGroup");
        Integer specialtyIdx = getMappedIndex("speciality");
        Integer sourceIdx = getMappedIndex("source");
        Integer inOutPatientIdx = getMappedIndex("inOutPatient");
        Integer yearIdx = getMappedIndex("year");
        Integer phenotypeIdx = getMappedIndex("phenotype");

        Isolate isolate = new Isolate();
        String isolateIdValue = getCell(isolateIdIdx);
        if (isolateIdValue == null || isolateIdValue.isBlank()) {
            throw new IllegalArgumentException("Missing isolateId");
        }
        isolate.setCsvIsolateId(isolateIdValue.trim());
        isolate.setSourceUploadId(sourceUploadId);
        isolate.setCreatedBy(uploadUser);
        isolate.setUpdatedBy(uploadUser);
        isolate.setStudy(getCell(studyIdx));

        String rawSpecies = getCell(speciesIdx);
        final String speciesValue = taxonomy.pathogen(rawSpecies).species();
        String familyValue = getCell(familyIdx);
        String countryValue = getCell(countryIdx);
        String stateValue = getCell(stateIdx);
        String genderValue = getCell(genderIdx);
        String ageGroupValue = getCell(ageGroupIdx);
        String specialtyValue = getCell(specialtyIdx);
        String sourceValue = getCell(sourceIdx);
        String inOutPatientValue = getCell(inOutPatientIdx);
        String yearValue = getCell(yearIdx);
        String phenotypeValue = getCell(phenotypeIdx);

        if (countryValue == null || countryValue.isBlank()) {
            throw new IllegalArgumentException("Missing country");
        }
        if (rawSpecies == null || rawSpecies.isBlank()) {
            throw new IllegalArgumentException("Missing species");
        }
        if (yearValue == null || yearValue.isBlank() || AmrIngestionConstants.Parsing.YEAR_PLACEHOLDER.equals(yearValue.trim())) {
            throw new IllegalArgumentException("Missing year");
        }

        Country country = CSVParserUtil.getOrCreate(countryValue.toLowerCase(), countryCache,
                k -> countryService.findByNameIgnoreCase(k),
                k -> {
                    Country c = new Country();
                    c.setName(countryValue);
                    return c;
                },
                countryService::saveCountry);
        isolate.setCountry(country);

        State state = null;
        if (stateValue != null && !stateValue.isBlank()) {
            state = CSVParserUtil.getOrCreate(stateValue.toLowerCase(), stateCache,
                    k -> stateService.findByNameIgnoreCase(k),
                    k -> {
                        State s = new State();
                        s.setName(stateValue);
                        s.setCountry(country);
                        return s;
                    },
                    stateService::saveState);
        }
        isolate.setState(state);

        var pathogenMapping = taxonomy.pathogen(speciesValue, null, familyValue);
        String normalizedFamily = pathogenMapping.family();
        String derivedGenus = pathogenMapping.genus();
        String speciesKey = speciesValue.toLowerCase();
        Pathogen pathogen = CSVParserUtil.getOrCreate(speciesKey, pathogenCache,
                k -> pathogenService.findBySpeciesIgnoreCase(k),
                k -> {
                    Pathogen p = new Pathogen();
                    p.setSpecies(speciesValue);
                    p.setGenus(derivedGenus);
                    p.setFamily(normalizedFamily);
                    return p;
                },
                pathogenService::savePathogen);

        boolean pathogenUpdated = !java.util.Objects.equals(pathogen.getGenus(), derivedGenus)
                || !java.util.Objects.equals(pathogen.getFamily(), normalizedFamily);
        pathogen.setGenus(derivedGenus);
        pathogen.setFamily(normalizedFamily);

        if (pathogenUpdated) {
            pathogen = pathogenService.savePathogen(pathogen);
            pathogenCache.put(speciesKey, pathogen);
        }
        isolate.setPathogen(pathogen);

        Integer parsedYear = CSVParserUtil.parseIntegerValue(yearValue);
        if (parsedYear == null) {
            throw new IllegalArgumentException("Invalid year: " + yearValue);
        }
        isolate.setYear(parsedYear);

        Phenotype phenotype = null;
        if (phenotypeValue != null && !phenotypeValue.isBlank()) {
            phenotype = CSVParserUtil.getOrCreate(phenotypeValue.toLowerCase(), phenotypeCache,
                    k -> phenotypeService.findByNameIgnoreCase(k),
                    k -> {
                        Phenotype ph = new Phenotype();
                        ph.setName(phenotypeValue);
                        return ph;
                    },
                    phenotypeService::savePhenotype);
        }
        isolate.setPhenotype(phenotype);

        if (genderValue != null) {
            switch (genderValue.toLowerCase()) {
                case "male" -> isolate.setGender(Gender.MALE);
                case "female" -> isolate.setGender(Gender.FEMALE);
                default -> isolate.setGender(Gender.UNKNOWN);
            }
        }

        AgeGroup ageGroup = null;
        if (ageGroupValue != null && !ageGroupValue.isBlank()) {
            ageGroup = CSVParserUtil.getOrCreate(ageGroupValue.toLowerCase(), ageGroupCache,
                    k -> ageGroupService.findByAgeGroupIgnoreCase(k),
                    k -> {
                        AgeGroup ag = new AgeGroup();
                        ag.setAgeGroup(ageGroupValue);
                        return ag;
                    },
                    ageGroupService::saveAgeGroup);
        }
        isolate.setAgeGroup(ageGroup);

        if (inOutPatientValue != null) {
            switch (inOutPatientValue.toLowerCase()) {
                case "inpatient" -> isolate.setPatientType(PatientType.INPATIENT);
                case "outpatient" -> isolate.setPatientType(PatientType.OUTPATIENT);
                default -> isolate.setPatientType(PatientType.UNKNOWN);
            }
        }

        LuSpecialty specialty = null;
        if (specialtyValue != null && !specialtyValue.isBlank()) {
            specialty = CSVParserUtil.getOrCreate(specialtyValue.toLowerCase(), specialtyCache,
                    k -> luSpecialtyService.findByNameIgnoreCase(k),
                    k -> {
                        LuSpecialty s = new LuSpecialty();
                        s.setName(specialtyValue);
                        return s;
                    },
                    luSpecialtyService::saveSpecialty);
        }
        isolate.setSpecialty(specialty);

        LuSource source = null;
        if (sourceValue != null && !sourceValue.isBlank()) {
            source = CSVParserUtil.getOrCreate(sourceValue.toLowerCase(), sourceCache,
                    k -> luSourceService.findByNameIgnoreCase(k),
                    k -> {
                        LuSource s = new LuSource();
                        s.setName(sourceValue);
                        return s;
                    },
                    luSourceService::saveSource);
        }
        isolate.setSource(source);

        List<AntibioticResult> abResults = buildAntibioticResults(isolate);
        List<IsolateGene> isolateGenes = buildIsolateGenes(isolate);

        for (AntibioticResult result : abResults) {
            result.setIsolate(isolate);
        }
        for (IsolateGene isolateGene : isolateGenes) {
            isolateGene.setIsolate(isolate);
        }

        isolate.setAntibioticResults(abResults);
        isolate.setIsolateGenes(isolateGenes);
        return new CsvEntityRow(isolate, abResults, isolateGenes);
    }

    private List<AntibioticResult> buildAntibioticResults(Isolate isolate) throws Exception {
        List<AntibioticResult> abResults = new ArrayList<>();
        for (int[] pair : antibioticPairs) {
            final int antibioticIdx = pair[0];
            final int interpretationIdx = pair[1];
            if (antibioticIdx >= row.length) {
                continue;
            }

            var drugMapping = taxonomy.drug(header[antibioticIdx]);
            String drugNameRaw = drugMapping.name();
            String drugNameKey = drugNameRaw.toLowerCase();
            Drug drug = CSVParserUtil.getOrCreate(drugNameKey, drugCache,
                    k -> drugService.findByNameIgnoreCase(k),
                    k -> {
                        Drug d = new Drug();
                        d.setName(drugNameRaw);
                        d.setDrugClass(drugMapping.drugClass());
                        d.setAwareCategory(drugMapping.aware());
                        return d;
                    },
                    drugService::saveDrug);

            String mappedClass = drugMapping.drugClass();
            String mappedAware = drugMapping.aware();
            boolean drugUpdated = false;
            if (!java.util.Objects.equals(drug.getDrugClass(), mappedClass)) {
                drug.setDrugClass(mappedClass);
                drugUpdated = true;
            }
            if (!java.util.Objects.equals(drug.getAwareCategory(), mappedAware)) {
                drug.setAwareCategory(mappedAware);
                drugUpdated = true;
            }
            if (drugUpdated) {
                drug = drugService.saveDrug(drug);
                drugCache.put(drugNameKey, drug);
            }

            String micText = row[antibioticIdx];
            String interpretationStr = (interpretationIdx < row.length) ? row[interpretationIdx] : null;
            AntibioticResult abResult = new AntibioticResult();
            abResult.setDrug(drug);
            abResult.setMicText(micText);
            abResult.setMicValue(CSVParserUtil.parseMicToDouble(micText));
            abResult.setYear(isolate.getYear());
            String v = interpretationStr == null ? "" : interpretationStr.trim().toLowerCase();
            if (v.equals(AmrIngestionConstants.Parsing.INTERPRETATION_S)
                    || v.startsWith(AmrIngestionConstants.Parsing.INTERPRETATION_SUS)) {
                abResult.setInterpretation(Interpretation.SUSCEPTIBLE);
            } else if (v.equals(AmrIngestionConstants.Parsing.INTERPRETATION_I)
                    || v.startsWith(AmrIngestionConstants.Parsing.INTERPRETATION_INT)) {
                abResult.setInterpretation(Interpretation.INTERMEDIATE);
            } else if (v.equals(AmrIngestionConstants.Parsing.INTERPRETATION_R)
                    || v.startsWith(AmrIngestionConstants.Parsing.INTERPRETATION_RES)) {
                abResult.setInterpretation(Interpretation.RESISTANT);
            } else {
                continue;
            }
            abResults.add(abResult);
        }
        return abResults;
    }

    private List<IsolateGene> buildIsolateGenes(Isolate isolate) throws Exception {
        List<IsolateGene> isolateGenes = new ArrayList<>();
        if (geneStart >= 0) {
            for (int i = geneStart; i < geneEndExclusive && i < header.length && i < row.length; i++) {
                final int idx = i;
                final String headerVal = header[idx];
                String geneName = headerVal.trim().toLowerCase();
                Gene gene = CSVParserUtil.getOrCreate(geneName, geneCache,
                        k -> geneService.findByNameIgnoreCase(k),
                        k -> {
                            Gene g = new Gene();
                            g.setName(headerVal);
                            return g;
                        },
                        geneService::saveGene);
                String detected = row[idx];
                if (gene != null && detected != null && !detected.isEmpty()
                        && !detected.equalsIgnoreCase(AmrIngestionConstants.Parsing.GENE_NEG)) {
                    IsolateGene isolateGene = new IsolateGene();
                    isolateGene.setGene(gene);
                    isolateGene.setDetected(true);
                    isolateGene.setVariant(detected);
                    isolateGene.setYear(isolate.getYear());
                    isolateGenes.add(isolateGene);
                }
            }
        }
        return isolateGenes;
    }

    private Integer getMappedIndex(String key) {
        return mappedFieldIndexes.get(key);
    }

    private String getCell(Integer idx) {
        if (idx == null || idx < 0 || idx >= row.length) {
            return null;
        }
        String value = row[idx];
        return value == null ? null : value.trim();
    }
}