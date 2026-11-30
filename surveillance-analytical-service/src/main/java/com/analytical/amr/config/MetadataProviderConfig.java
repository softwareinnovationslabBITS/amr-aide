package com.analytical.amr.config;

import com.analytical.amr.service.*;
import com.analytical.amr.util.DropdownMapper;
import com.analytical.amr.util.MetadataProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Configuration for metadata provider map (dropdown options).
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Configuration
public class MetadataProviderConfig {

    /** Builds the map of metadata providers keyed by dropdown type name. */
    @Bean(name = "customMetadataProviderMap")
    public Map<String, MetadataProvider> metadataProviderMap(
            CountryService countryService,
            StateService stateService,
            PathogenService pathogenService,
            DrugService drugService,
            GeneService geneService,
            YearLookupService yearLookupService,
            AgeGroupService ageGroupService,
            LuSourceService sourceLookupService,
            LuSpecialtyService specialtyLookupService,
            PhenotypeService phenotypeService) {

        Map<String, MetadataProvider> providerMap = new HashMap<>();

        providerMap.put("countries", () -> countryService.getAllCountries().stream()
                .map(country -> DropdownMapper.map(country.getIso3(), country.getName()))
                .toList());

        providerMap.put("states", () -> stateService.getAllStates().stream()
                .map(state -> DropdownMapper.map(
                        state.getCode() != null ? state.getCode() : String.valueOf(state.getStateId()),
                        state.getName()))
                .toList());

        providerMap.put("pathogen-genus", () -> pathogenService.getUniqueGenera().stream()
                .map(genus -> DropdownMapper.map(genus, genus))
                .toList());

        providerMap.put("drugs", () -> drugService.getAllDrugs().stream()
                .map(drug -> DropdownMapper.map(
                        String.valueOf(drug.getDrugId()),
                        drug.getName()))
                .toList());

        providerMap.put("genes", () -> geneService.getAllGenes().stream()
                .map(gene -> DropdownMapper.map(
                        String.valueOf(gene.getGeneId()),
                        gene.getName()))
                .toList());

        providerMap.put("years", () -> yearLookupService.getAllYears().stream()
                .map(year -> DropdownMapper.map(
                        String.valueOf(year.getYear()),
                        String.valueOf(year.getYear())))
                .toList());

        providerMap.put("age-groups", () -> ageGroupService.getAllAgeGroups().stream()
                .map(ageGroup -> DropdownMapper.map(
                        String.valueOf(ageGroup.getAgeGroupId()),
                        ageGroup.getAgeGroup()))
                .toList());

        providerMap.put("sources", () -> sourceLookupService.getAllSources().stream()
                .map(source -> DropdownMapper.map(
                        String.valueOf(source.getSourceId()),
                        source.getName()))
                .toList());

        providerMap.put("specialties", () -> specialtyLookupService.getAllSpecialties().stream()
                .map(specialty -> DropdownMapper.map(
                        String.valueOf(specialty.getSpecialtyId()),
                        specialty.getName()))
                .toList());

        providerMap.put("phenotypes", () -> phenotypeService.getAllPhenotypes().stream()
                .map(phenotype -> DropdownMapper.map(
                        String.valueOf(phenotype.getPhenotypeId()),
                        phenotype.getName()))
                .toList());

        providerMap.put("antibiotic-classes", () -> drugService.getUniqueDrugClasses().stream()
                .map(drugClass -> DropdownMapper.map(drugClass, drugClass))
                .toList());

        return providerMap;
    }
}
