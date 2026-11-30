package com.analytical.ehr.service;

import com.analytical.ehr.dto.DistributionSummary;
import com.analytical.ehr.dto.ResistanceSummary;
import com.analytical.ehr.repository.FactAmrRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for EHR resistance summary charts.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EhrSummaryService {

    private static final String WARD_CACHE = "ehrWardSummary";
    private static final String AGE_CACHE = "ehrAgeSummary";
    private static final String WARD_DISTRIBUTION_CACHE = "ehrWardDistribution";
    private static final String AGE_DISTRIBUTION_CACHE = "ehrAgeDistribution";
    private static final String AWARE_CACHE = "ehrAwareSummary";
    private static final String CULTURE_SOURCE_CACHE = "ehrCultureSourceSummary";
    private static final String STAY_DURATION_CACHE = "ehrStayDurationSummary";
    private static final String MDR_CACHE = "ehrMdrSummary";
    private static final String CACHE_KEY = "all";

    private final FactAmrRepository factAmrRepository;
    private final CacheManager cacheManager;

    public List<ResistanceSummary> getWardSummary(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getWardSummaryNonCached(organismFilter, antibioticFilter);
        }
        return getWardSummaryCached();
    }

    public List<ResistanceSummary> getAgeSummary(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getAgeSummaryNonCached(organismFilter, antibioticFilter);
        }
        return getAgeSummaryCached();
    }

    public List<DistributionSummary> getWardDistribution(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getWardDistributionNonCached(organismFilter, antibioticFilter);
        }
        return getWardDistributionCached();
    }

    public List<DistributionSummary> getAgeDistribution(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getAgeDistributionNonCached(organismFilter, antibioticFilter);
        }
        return getAgeDistributionCached();
    }

    public List<ResistanceSummary> getAwareSummary(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getAwareSummaryNonCached(organismFilter, antibioticFilter);
        }
        return getAwareSummaryCached();
    }

    public List<ResistanceSummary> getCultureSourceSummary(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getCultureSourceSummaryNonCached(organismFilter, antibioticFilter);
        }
        return getCultureSourceSummaryCached();
    }

    public List<ResistanceSummary> getStayDurationSummary(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getStayDurationSummaryNonCached(organismFilter, antibioticFilter);
        }
        return getStayDurationSummaryCached();
    }

    public List<DistributionSummary> getMdrSummary(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getMdrSummaryNonCached(organismFilter, antibioticFilter);
        }
        return getMdrSummaryCached();
    }

    public List<ResistanceSummary> getGenderResistance(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getGenderResistanceNonCached(organismFilter, antibioticFilter);
        }
        return getGenderResistanceCached();
    }

    public List<DistributionSummary> getGenderDistribution(List<String> organismFilter, List<String> antibioticFilter) {
        if (hasSelectionFilters(organismFilter, antibioticFilter)) {
            return getGenderDistributionNonCached(organismFilter, antibioticFilter);
        }
        return getGenderDistributionCached();
    }

    private List<ResistanceSummary> getGenderResistanceCached() {
        try {
            Cache cache = cacheManager.getCache("ehrGenderSummary");
            if (cache != null) {
                List<ResistanceSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }
            log.info("Generating and caching gender resistance summary");
            List<ResistanceSummary> computed = buildSummaries(factAmrRepository.findGenderResistanceSummaryCached());
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached gender resistance summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getGenderResistanceNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating gender resistance summary with filters - organisms: {}, antibiotics: {}", organismFilter, antibioticFilter);
            return buildSummaries(factAmrRepository.findGenderResistanceSummaryFiltered(toArray(organismFilter), toArray(antibioticFilter)));
        } catch (Exception e) {
            log.warn("Error fetching filtered gender resistance summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<DistributionSummary> getGenderDistributionCached() {
        try {
            Cache cache = cacheManager.getCache("ehrGenderDistribution");
            if (cache != null) {
                List<DistributionSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }
            log.info("Generating and caching gender distribution");
            List<DistributionSummary> computed = buildDistributionSummaries(factAmrRepository.findGenderDistributionCached());
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached gender distribution, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<DistributionSummary> getGenderDistributionNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating gender distribution with filters - organisms: {}, antibiotics: {}", organismFilter, antibioticFilter);
            return buildDistributionSummaries(factAmrRepository.findGenderDistributionFiltered(toArray(organismFilter), toArray(antibioticFilter)));
        } catch (Exception e) {
            log.warn("Error fetching filtered gender distribution, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getWardSummaryCached() {
        try {
            Cache cache = cacheManager.getCache(WARD_CACHE);
            if (cache != null) {
                List<ResistanceSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }

            log.info("Generating and caching ward resistance summary");
            List<ResistanceSummary> computed = buildSummaries(factAmrRepository.findWardResistanceSummaryCached());
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached ward summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getWardSummaryNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating ward resistance summary with filters - organisms: {}, antibiotics: {}",
                    organismFilter, antibioticFilter);
            return buildSummaries(factAmrRepository.findWardResistanceSummaryFiltered(
                    toArray(organismFilter), toArray(antibioticFilter)));
        } catch (Exception e) {
            log.warn("Error fetching filtered ward summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getAgeSummaryCached() {
        try {
            Cache cache = cacheManager.getCache(AGE_CACHE);
            if (cache != null) {
                List<ResistanceSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }

            log.info("Generating and caching age-group resistance summary");
            List<ResistanceSummary> computed = buildSummaries(normalizeAgeResistanceRows(factAmrRepository.findAgeResistanceSummaryCached()));
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached age summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getAgeSummaryNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating age-group resistance summary with filters - organisms: {}, antibiotics: {}",
                    organismFilter, antibioticFilter);
            return buildSummaries(normalizeAgeResistanceRows(factAmrRepository.findAgeResistanceSummaryFiltered(
                    toArray(organismFilter), toArray(antibioticFilter))));
        } catch (Exception e) {
            log.warn("Error fetching filtered age summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<DistributionSummary> getWardDistributionCached() {
        try {
            Cache cache = cacheManager.getCache(WARD_DISTRIBUTION_CACHE);
            if (cache != null) {
                List<DistributionSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }

            log.info("Generating and caching ward distribution");
            List<DistributionSummary> computed = buildDistributionSummaries(factAmrRepository.findWardDistributionCached());
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached ward distribution, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<DistributionSummary> getWardDistributionNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating ward distribution with filters - organisms: {}, antibiotics: {}",
                    organismFilter, antibioticFilter);
            return buildDistributionSummaries(factAmrRepository.findWardDistributionFiltered(
                    toArray(organismFilter), toArray(antibioticFilter)));
        } catch (Exception e) {
            log.warn("Error fetching filtered ward distribution, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<DistributionSummary> getAgeDistributionCached() {
        try {
            Cache cache = cacheManager.getCache(AGE_DISTRIBUTION_CACHE);
            if (cache != null) {
                List<DistributionSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }

            log.info("Generating and caching age-group distribution");
            List<DistributionSummary> computed = buildDistributionSummaries(normalizeAgeDistributionRows(factAmrRepository.findAgeDistributionCached()));
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached age distribution, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<DistributionSummary> getAgeDistributionNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating age-group distribution with filters - organisms: {}, antibiotics: {}",
                    organismFilter, antibioticFilter);
            return buildDistributionSummaries(normalizeAgeDistributionRows(factAmrRepository.findAgeDistributionFiltered(
                    toArray(organismFilter), toArray(antibioticFilter))));
        } catch (Exception e) {
            log.warn("Error fetching filtered age distribution, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getAwareSummaryCached() {
        try {
            Cache cache = cacheManager.getCache(AWARE_CACHE);
            if (cache != null) {
                List<ResistanceSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }
            log.info("Generating and caching AWaRe resistance summary");
            List<ResistanceSummary> computed = buildSummaries(factAmrRepository.findAwareSummaryCached());
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached aware summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getAwareSummaryNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating AWaRe summary with filters - organisms: {}, antibiotics: {}", organismFilter, antibioticFilter);
            return buildSummaries(factAmrRepository.findAwareSummaryFiltered(toArray(organismFilter), toArray(antibioticFilter)));
        } catch (Exception e) {
            log.warn("Error fetching filtered aware summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getCultureSourceSummaryCached() {
        try {
            Cache cache = cacheManager.getCache(CULTURE_SOURCE_CACHE);
            if (cache != null) {
                List<ResistanceSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }
            log.info("Generating and caching culture source summary");
            List<ResistanceSummary> computed = buildSummaries(factAmrRepository.findCultureSourceSummaryCached());
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached culture source summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getCultureSourceSummaryNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating culture source summary with filters - organisms: {}, antibiotics: {}", organismFilter, antibioticFilter);
            return buildSummaries(factAmrRepository.findCultureSourceSummaryFiltered(toArray(organismFilter), toArray(antibioticFilter)));
        } catch (Exception e) {
            log.warn("Error fetching filtered culture source summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getStayDurationSummaryCached() {
        try {
            Cache cache = cacheManager.getCache(STAY_DURATION_CACHE);
            if (cache != null) {
                List<ResistanceSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }
            log.info("Generating and caching stay duration summary");
            List<ResistanceSummary> computed = buildSummaries(factAmrRepository.findStayDurationSummaryCached());
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached stay duration summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<ResistanceSummary> getStayDurationSummaryNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating stay duration summary with filters - organisms: {}, antibiotics: {}", organismFilter, antibioticFilter);
            return buildSummaries(factAmrRepository.findStayDurationSummaryFiltered(toArray(organismFilter), toArray(antibioticFilter)));
        } catch (Exception e) {
            log.warn("Error fetching filtered stay duration summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<DistributionSummary> getMdrSummaryCached() {
        try {
            Cache cache = cacheManager.getCache(MDR_CACHE);
            if (cache != null) {
                List<DistributionSummary> cached = cache.get(CACHE_KEY, List.class);
                if (cached != null && !cached.isEmpty()) {
                    return cached;
                }
            }
            log.info("Generating and caching MDR spectrum summary");
            List<DistributionSummary> computed = buildDistributionSummaries(factAmrRepository.findMdrSummaryCached());
            if (cache != null && !computed.isEmpty()) {
                cache.put(CACHE_KEY, computed);
            }
            return computed;
        } catch (Exception e) {
            log.warn("Error fetching cached MDR summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<DistributionSummary> getMdrSummaryNonCached(List<String> organismFilter, List<String> antibioticFilter) {
        try {
            log.info("Generating MDR spectrum summary with filters - organisms: {}, antibiotics: {}", organismFilter, antibioticFilter);
            return buildDistributionSummaries(factAmrRepository.findMdrSummaryFiltered(toArray(organismFilter), toArray(antibioticFilter)));
        } catch (Exception e) {
            log.warn("Error fetching filtered MDR summary, returning empty list", e);
            return new ArrayList<>();
        }
    }

    private List<Object[]> normalizeAgeResistanceRows(List<Object[]> rows) {
        Map<String, long[]> totals = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String label = row[0] == null ? null : row[0].toString();
            String category = com.analytical.ehr.util.ClinicalAgeGroupNormalizer.normalize(label, null);
            if (category == null) category = "Unknown";
            long[] counts = totals.computeIfAbsent(category, ignored -> new long[4]);
            for (int i = 0; i < 4; i++) if (row[i + 1] instanceof Number number) counts[i] += number.longValue();
        }
        return totals.entrySet().stream().map(entry -> new Object[]{entry.getKey(), entry.getValue()[0], entry.getValue()[1], entry.getValue()[2], entry.getValue()[3]}).toList();
    }

    private List<Object[]> normalizeAgeDistributionRows(List<Object[]> rows) {
        Map<String, Long> totals = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String label = row[0] == null ? null : row[0].toString();
            String category = com.analytical.ehr.util.ClinicalAgeGroupNormalizer.normalize(label, null);
            if (category == null) category = "Unknown";
            long count = row[1] instanceof Number number ? number.longValue() : 0L;
            totals.merge(category, count, Long::sum);
        }
        return totals.entrySet().stream().map(entry -> new Object[]{entry.getKey(), entry.getValue()}).toList();
    }

    private List<ResistanceSummary> buildSummaries(List<Object[]> rows) {
        List<ResistanceSummary> summaries = new ArrayList<>();
        for (Object[] row : rows) {
            String category = row[0] != null ? row[0].toString() : "Unknown";
            long total = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            long resistant = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            long susceptible = row[3] != null ? ((Number) row[3]).longValue() : 0L;
            long intermediate = row[4] != null ? ((Number) row[4]).longValue() : 0L;
            double resistanceRate = total > 0 ? (resistant * 100.0) / total : 0.0;

            summaries.add(ResistanceSummary.builder()
                    .category(category)
                    .totalCount(total)
                    .resistantCount(resistant)
                    .susceptibleCount(susceptible)
                    .intermediateCount(intermediate)
                    .resistanceRate(Math.round(resistanceRate * 100.0) / 100.0)
                    .build());
        }
        return summaries;
    }

    private List<DistributionSummary> buildDistributionSummaries(List<Object[]> rows) {
        List<DistributionSummary> summaries = new ArrayList<>();
        long total = rows.stream()
                .filter(row -> row.length > 1 && row[1] != null)
                .mapToLong(row -> ((Number) row[1]).longValue())
                .sum();

        for (Object[] row : rows) {
            String category = row[0] != null ? row[0].toString() : "Unknown";
            long count = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            double percentage = total > 0 ? (count * 100.0) / total : 0.0;
            summaries.add(DistributionSummary.builder()
                    .category(category)
                    .totalCount(count)
                    .percentage(Math.round(percentage * 100.0) / 100.0)
                    .build());
        }
        return summaries;
    }

    private boolean hasSelectionFilters(List<String> organismFilter, List<String> antibioticFilter) {
        return (organismFilter != null && !organismFilter.isEmpty())
                || (antibioticFilter != null && !antibioticFilter.isEmpty());
    }

    private String[] toArray(List<String> values) {
        if (values == null || values.isEmpty()) {
            return new String[0];
        }
        return values.toArray(new String[0]);
    }
}
