package com.analytical.amr.service;

import com.analytical.amr.dto.CategoryCountDTO;
import com.analytical.amr.dto.ChartFilterDTO;
import com.analytical.amr.dto.GeneDistributionDTO;
import com.analytical.amr.dto.ResistanceTrendDTO;
import com.analytical.amr.dto.ResistanceCategoryDTO;
import com.analytical.amr.repository.ChartRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for chart data generation.
 *
 * @author vishrut.bhushan
 * @version 2.1
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ChartService {

    private final ChartRepository chartRepository;

    /** Returns cached resistance trend data with no filters applied. */
    @Cacheable(value = "filteredResistanceTrendAll", key = "'all'", unless = "#result == null || #result.isEmpty()")
    public List<ResistanceTrendDTO> getFilteredResistanceTrendCached() {
        log.info("Computing and caching filtered resistance trend data.");
        return buildFilteredResistanceTrend(new ChartFilterDTO(), true);
    }

    /** Computes resistance trend data for the given filters without caching. */
    public List<ResistanceTrendDTO> getFilteredResistanceTrendNonCached(ChartFilterDTO filters) {
        log.info("Computing filtered resistance trend data with filters: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());
        return buildFilteredResistanceTrend(filters, false);
    }

    private List<ResistanceTrendDTO> buildFilteredResistanceTrend(ChartFilterDTO filters, boolean useMaterializedView) {
        if (useMaterializedView && hasSelectionFilters(filters)) {
            throw new IllegalArgumentException("Cached trend endpoint supports only no-filter requests");
        }
        List<Object[]> results = useMaterializedView
                ? chartRepository.findResistanceTrendCached()
            : chartRepository.findResistanceTrendFiltered(
            filters.getAntibioticClassesArray(),
            filters.getPathogenGenusArray(),
            filters.getCountriesArray());

        if (useMaterializedView && results.isEmpty()) {
            log.info("Trend materialized view returned no rows for no-filter request.");
        }

        List<ResistanceTrendDTO> trends = new ArrayList<>();
        for (Object[] row : results) {
            ResistanceTrendDTO dto = new ResistanceTrendDTO();
            dto.setYear((Integer) row[0]);
            dto.setResistanceRate(row[1] != null ? ((Number) row[1]).doubleValue() : 0.0);
            dto.setSusceptibilityRate(row[2] != null ? ((Number) row[2]).doubleValue() : 0.0);
            dto.setTotalSamples(row[3] != null ? ((Number) row[3]).longValue() : 0L);
            trends.add(dto);
        }
        return trends;
    }

    /** Returns cached source distribution data with no filters applied. */
    @Cacheable(value = "filteredSourceDistributionAll", key = "'all'", unless = "#result == null || #result.isEmpty()")
    public List<CategoryCountDTO> getFilteredSourceDistributionCached() {
        log.info("Computing and caching filtered source distribution data.");
        return buildFilteredSourceDistribution(new ChartFilterDTO(), true);
    }

    /** Computes source distribution data for the given filters without caching. */
    public List<CategoryCountDTO> getFilteredSourceDistributionNonCached(ChartFilterDTO filters) {
        log.info("Computing filtered source distribution data with filters: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());
        return buildFilteredSourceDistribution(filters, false);
    }

    private List<CategoryCountDTO> buildFilteredSourceDistribution(ChartFilterDTO filters, boolean useMaterializedView) {
        if (useMaterializedView && hasSelectionFilters(filters)) {
            throw new IllegalArgumentException("Cached source distribution endpoint supports only no-filter requests");
        }
        List<Object[]> results = useMaterializedView
                ? chartRepository.findSourceDistributionCached()
            : chartRepository.findSourceDistributionFiltered(
            filters.getAntibioticClassesArray(),
            filters.getPathogenGenusArray(),
            filters.getCountriesArray());

        if (useMaterializedView && results.isEmpty()) {
            log.info("Source materialized view returned no rows for no-filter request.");
        }

        List<CategoryCountDTO> distribution = new ArrayList<>();
        long total = results.stream().mapToLong(r -> ((Number) r[1]).longValue()).sum();
        for (Object[] row : results) {
            String category = (String) row[0];
            Long count = ((Number) row[1]).longValue();
            Double percentage = (count * 100.0) / total;
            distribution.add(new CategoryCountDTO(category, count, percentage));
        }
        return distribution;
    }

    /** Returns cached age distribution data with no filters applied. */
    @Cacheable(value = "filteredAgeDistributionAll", key = "'all'", unless = "#result == null || #result.isEmpty()")
    public List<CategoryCountDTO> getFilteredAgeDistributionCached() {
        log.info("Computing and caching filtered age distribution data.");
        return buildFilteredAgeDistribution(new ChartFilterDTO(), true);
    }

    /** Computes age distribution data for the given filters without caching. */
    public List<CategoryCountDTO> getFilteredAgeDistributionNonCached(ChartFilterDTO filters) {
        log.info("Computing filtered age distribution data with filters: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());
        return buildFilteredAgeDistribution(filters, false);
    }

    private List<CategoryCountDTO> buildFilteredAgeDistribution(ChartFilterDTO filters, boolean useMaterializedView) {
        if (useMaterializedView && hasSelectionFilters(filters)) {
            throw new IllegalArgumentException("Cached age distribution endpoint supports only no-filter requests");
        }
        List<Object[]> results = useMaterializedView
                ? chartRepository.findAgeDistributionCached()
            : chartRepository.findAgeDistributionFiltered(
            filters.getAntibioticClassesArray(),
            filters.getPathogenGenusArray(),
            filters.getCountriesArray());

        if (useMaterializedView && results.isEmpty()) {
            log.info("Age materialized view returned no rows for no-filter request.");
        }

        List<CategoryCountDTO> distribution = new ArrayList<>();
        results = normalizeAgeDistributionRows(results);
        long total = results.stream().mapToLong(r -> ((Number) r[1]).longValue()).sum();
        for (Object[] row : results) {
            String category = (String) row[0];
            Long count = ((Number) row[1]).longValue();
            Double percentage = (count * 100.0) / total;
            distribution.add(new CategoryCountDTO(category, count, percentage));
        }
        return distribution;
    }

    /** Returns cached source resistance rates with no filters applied. */
    @Cacheable(value = "filteredSourceResistanceAll", key = "'all'", unless = "#result == null || #result.isEmpty()")
    public List<ResistanceCategoryDTO> getFilteredSourceResistanceRatesCached() {
        log.info("Computing and caching filtered source resistance rate data.");
        return buildSourceResistanceRates(new ChartFilterDTO(), true);
    }

    /** Computes source resistance rate data for the given filters without caching. */
    public List<ResistanceCategoryDTO> getFilteredSourceResistanceRatesNonCached(ChartFilterDTO filters) {
        log.info("Computing filtered source resistance rate data with filters: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());
        return buildSourceResistanceRates(filters, false);
    }

    private List<ResistanceCategoryDTO> buildSourceResistanceRates(ChartFilterDTO filters, boolean useMaterializedView) {
        if (useMaterializedView && hasSelectionFilters(filters)) {
            throw new IllegalArgumentException("Cached source resistance endpoint supports only no-filter requests");
        }
        List<Object[]> results = useMaterializedView
                ? chartRepository.findSourceResistanceRatesCached()
            : chartRepository.findSourceResistanceRatesFiltered(
            filters.getAntibioticClassesArray(),
            filters.getPathogenGenusArray(),
            filters.getCountriesArray());

        if (useMaterializedView && results.isEmpty()) {
            log.info("Source resistance materialized view returned no rows for no-filter request.");
        }

        return buildResistanceCategories(results);
    }

    /** Returns cached age-group resistance rates with no filters applied. */
    @Cacheable(value = "filteredAgeResistanceAll", key = "'all'", unless = "#result == null || #result.isEmpty()")
    public List<ResistanceCategoryDTO> getFilteredAgeResistanceRatesCached() {
        log.info("Computing and caching filtered age resistance rate data.");
        return buildAgeResistanceRates(new ChartFilterDTO(), true);
    }

    /** Computes age-group resistance rate data for the given filters without caching. */
    public List<ResistanceCategoryDTO> getFilteredAgeResistanceRatesNonCached(ChartFilterDTO filters) {
        log.info("Computing filtered age resistance rate data with filters: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());
        return buildAgeResistanceRates(filters, false);
    }

    private List<ResistanceCategoryDTO> buildAgeResistanceRates(ChartFilterDTO filters, boolean useMaterializedView) {
        if (useMaterializedView && hasSelectionFilters(filters)) {
            throw new IllegalArgumentException("Cached age resistance endpoint supports only no-filter requests");
        }
        List<Object[]> results = useMaterializedView
                ? chartRepository.findAgeResistanceRatesCached()
            : chartRepository.findAgeResistanceRatesFiltered(
            filters.getAntibioticClassesArray(),
            filters.getPathogenGenusArray(),
            filters.getCountriesArray());

        if (useMaterializedView && results.isEmpty()) {
            log.info("Age resistance materialized view returned no rows for no-filter request.");
        }

        return buildResistanceCategories(normalizeAgeResistanceRows(results));
    }

    private List<Object[]> normalizeAgeDistributionRows(List<Object[]> rows) {
        Map<String, Long> totals = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String category = com.analytical.amr.util.AgeGroupNormalizer.normalize((String) row[0]);
            totals.merge(category, ((Number) row[1]).longValue(), Long::sum);
        }
        return totals.entrySet().stream().map(entry -> new Object[]{entry.getKey(), entry.getValue()}).toList();
    }

    private List<Object[]> normalizeAgeResistanceRows(List<Object[]> rows) {
        Map<String, long[]> totals = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String category = com.analytical.amr.util.AgeGroupNormalizer.normalize((String) row[0]);
            long[] counts = totals.computeIfAbsent(category, ignored -> new long[3]);
            counts[0] += ((Number) row[1]).longValue();
            counts[1] += ((Number) row[2]).longValue();
            counts[2] += ((Number) row[3]).longValue();
        }
        return totals.entrySet().stream().map(entry -> new Object[]{entry.getKey(), entry.getValue()[0], entry.getValue()[1], entry.getValue()[2]}).toList();
    }

    /** Returns cached patient type distribution data with no filters applied. */
    @Cacheable(value = "filteredPatientTypeDistributionAll", key = "'all'", unless = "#result == null || #result.isEmpty()")
    public List<ResistanceCategoryDTO> getFilteredPatientTypeDistributionCached() {
        log.info("Computing and caching filtered patient type distribution data.");
        return buildPatientTypeDistribution(new ChartFilterDTO(), true);
    }

    /** Computes patient type distribution data for the given filters without caching. */
    public List<ResistanceCategoryDTO> getFilteredPatientTypeDistributionNonCached(ChartFilterDTO filters) {
        log.info("Computing filtered patient type distribution data with filters: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());
        return buildPatientTypeDistribution(filters, false);
    }

    private List<ResistanceCategoryDTO> buildPatientTypeDistribution(ChartFilterDTO filters, boolean useMaterializedView) {
        if (useMaterializedView && hasSelectionFilters(filters)) {
            throw new IllegalArgumentException("Cached patient type distribution endpoint supports only no-filter requests");
        }
        List<Object[]> results = useMaterializedView
                ? chartRepository.findPatientTypeDistributionCached()
            : chartRepository.findPatientTypeDistributionFiltered(
            filters.getAntibioticClassesArray(),
            filters.getPathogenGenusArray(),
            filters.getCountriesArray());

        if (useMaterializedView && results.isEmpty()) {
            log.info("Patient type materialized view returned no rows for no-filter request.");
        }

        return buildResistanceCategories(results);
    }

    private List<ResistanceCategoryDTO> buildResistanceCategories(List<Object[]> results) {
        List<ResistanceCategoryDTO> distribution = new ArrayList<>();
        for (Object[] row : results) {
            String category = row[0] != null ? row[0].toString() : "Unknown";
            long totalSamples = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            long resistantCount = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            long susceptibleCount = row[3] != null ? ((Number) row[3]).longValue() : 0L;
            double resistanceRate = totalSamples > 0 ? (resistantCount * 100.0) / totalSamples : 0.0;
            double susceptibilityRate = totalSamples > 0 ? (susceptibleCount * 100.0) / totalSamples : 0.0;
            distribution.add(new ResistanceCategoryDTO(
                    category,
                    totalSamples,
                    resistantCount,
                    susceptibleCount,
                    Math.round(resistanceRate * 100.0) / 100.0,
                    Math.round(susceptibilityRate * 100.0) / 100.0));
        }
        return distribution;
    }

    /** Returns cached AWaRe distribution data with no filters applied. */
    @Cacheable(value = "filteredAwareDistributionAll", key = "'all'", unless = "#result == null || #result.isEmpty()")
    public List<ResistanceCategoryDTO> getFilteredAwareDistributionCached() {
        log.info("Computing and caching AWaRe distribution data.");
        return buildFilteredAwareDistribution(new ChartFilterDTO(), true);
    }

    /** Computes AWaRe distribution data for given filters without caching. */
    public List<ResistanceCategoryDTO> getFilteredAwareDistributionNonCached(ChartFilterDTO filters) {
        log.info("Computing filtered AWaRe distribution data with filters: antibioticClasses={}, pathogenGenus={}, countries={}",
                filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());
        return buildFilteredAwareDistribution(filters, false);
    }

    private List<ResistanceCategoryDTO> buildFilteredAwareDistribution(ChartFilterDTO filters, boolean useMaterializedView) {
        if (useMaterializedView && hasSelectionFilters(filters)) {
            throw new IllegalArgumentException("Cached AWaRe distribution endpoint supports only no-filter requests");
        }
        List<Object[]> results = useMaterializedView
                ? chartRepository.findAwareDistributionCached()
                : chartRepository.findAwareDistributionFiltered(
                filters.getAntibioticClassesArray(),
                filters.getPathogenGenusArray(),
                filters.getCountriesArray());

        return buildResistanceCategories(results);
    }

    /** Returns cached gene distribution data with no filters applied. */
    @Cacheable(value = "filteredGeneDistributionAll", key = "'all'", unless = "#result == null || #result.isEmpty()")
    public List<GeneDistributionDTO> getFilteredGeneDistributionCached() {
        log.info("Computing and caching gene distribution data.");
        return buildFilteredGeneDistribution(new ChartFilterDTO(), true);
    }

    /** Computes gene distribution data for given filters without caching. */
    public List<GeneDistributionDTO> getFilteredGeneDistributionNonCached(ChartFilterDTO filters) {
        log.info("Computing filtered gene distribution data with filters: pathogenGenus={}, countries={}",
                filters.getPathogenGenus(), filters.getCountries());
        return buildFilteredGeneDistribution(filters, false);
    }

    private List<GeneDistributionDTO> buildFilteredGeneDistribution(ChartFilterDTO filters, boolean useMaterializedView) {
        if (useMaterializedView && hasSelectionFilters(filters)) {
            throw new IllegalArgumentException("Cached gene distribution endpoint supports only no-filter requests");
        }
        List<Object[]> results = useMaterializedView
                ? chartRepository.findGeneDistributionCached()
                : chartRepository.findGeneDistributionFiltered(
                filters.getPathogenGenusArray(),
                filters.getCountriesArray());

        List<GeneDistributionDTO> distribution = new ArrayList<>();
        long total = results.stream().mapToLong(r -> ((Number) r[2]).longValue()).sum();
        for (Object[] row : results) {
            String geneName = row[0] != null ? row[0].toString() : "Unknown";
            String geneFamily = row[1] != null ? row[1].toString() : "Others";
            long count = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            double percentage = total > 0 ? (count * 100.0) / total : 0.0;
            distribution.add(new GeneDistributionDTO(geneName, geneFamily, count, Math.round(percentage * 100.0) / 100.0));
        }
        return distribution;
    }

    private boolean hasSelectionFilters(ChartFilterDTO filter) {
        if (filter == null) {
            return false;
        }
        return (filter.getAntibioticClasses() != null && !filter.getAntibioticClasses().isEmpty())
            || (filter.getPathogenGenus() != null && !filter.getPathogenGenus().isEmpty())
            || (filter.getCountries() != null && !filter.getCountries().isEmpty());
    }
}
