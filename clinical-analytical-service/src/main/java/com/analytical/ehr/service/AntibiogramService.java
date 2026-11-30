package com.analytical.ehr.service;

import com.analytical.ehr.taxonomy.TaxonomyStore;
import com.analytical.ehr.dto.AntibiogramData;
import com.analytical.ehr.dto.AntibioticPairStats;
import com.analytical.ehr.dto.AntibioticClassData;
import com.analytical.ehr.dto.OrganismResistanceData;
import com.analytical.ehr.repository.AntibiogramFactViewRow;
import com.analytical.ehr.repository.FactAmrRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for calculating antibiogram data from AMR facts.
 * Provides resistance percentages by organism and antibiotic.
 *
 * @author prithvish
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AntibiogramService {

    private final TaxonomyStore taxonomy;
        private final FactAmrRepository factAmrRepository;
        private final CacheManager cacheManager;

        /** Returns antibiogram data, using cached baseline with fast in-memory slicing when filters apply. */
        public AntibiogramData generateAntibiogram(List<String> organismFilter, List<String> antibioticFilter) {
                AntibiogramData baseData = generateAntibiogramCached();
                if (hasSelectionFilters(organismFilter, antibioticFilter)) {
                        return filterAntibiogramData(baseData, organismFilter, antibioticFilter);
                }
                return baseData;
        }

        /** Returns cached no-filter antibiogram data. */
        public AntibiogramData generateAntibiogramCached() {
                Cache cache = cacheManager.getCache("antibiogram");
                if (cache != null) {
                        AntibiogramData cached = cache.get("all", AntibiogramData.class);
                        if (cached != null && cached.getTotalIsolates() != null && cached.getTotalIsolates() > 0) {
                                return cached;
                        }
                }

                log.info("Generating and caching no-filter antibiogram data");
                AntibiogramData computed = buildAntibiogram(Collections.emptyList(), Collections.emptyList());
                if (cache != null && computed.getTotalIsolates() != null && computed.getTotalIsolates() > 0) {
                        cache.put("all", computed);
                }
                return computed;
        }

        /** Returns non-cached filtered antibiogram data. */
        public AntibiogramData generateAntibiogramNonCached(List<String> organismFilter, List<String> antibioticFilter) {
                log.info("Generating non-cached antibiogram data with filters - organisms: {}, antibiotics: {}",
                        organismFilter, antibioticFilter);
                return buildAntibiogram(organismFilter, antibioticFilter);
        }

        /** Filters cached baseline antibiogram data in memory. */
        public AntibiogramData filterAntibiogramData(AntibiogramData baseData, List<String> organismFilter, List<String> antibioticFilter) {
                if (baseData == null || baseData.getOrganismData() == null || baseData.getOrganismData().isEmpty()) {
                        return AntibiogramData.builder()
                                        .antibioticClasses(Collections.emptyList())
                                        .organismData(Collections.emptyMap())
                                        .totalIsolates(0)
                                        .build();
                }

                Set<String> orgSet = (organismFilter != null && !organismFilter.isEmpty())
                                ? new HashSet<>(organismFilter)
                                : null;

                Set<String> abxSet = (antibioticFilter != null && !antibioticFilter.isEmpty())
                                ? new HashSet<>(antibioticFilter)
                                : null;

                Map<String, OrganismResistanceData> filteredOrganisms = new HashMap<>();
                int totalIsolates = 0;

                for (Map.Entry<String, OrganismResistanceData> entry : baseData.getOrganismData().entrySet()) {
                        String organismName = entry.getKey();
                        if (orgSet != null && !orgSet.contains(organismName)) {
                                continue;
                        }

                        OrganismResistanceData orig = entry.getValue();
                        Map<String, Double> resMap = orig.getResistancePercentages();
                        Map<String, AntibioticPairStats> pairMap = orig.getPairStats();

                        if (abxSet != null) {
                                if (resMap != null) {
                                        resMap = resMap.entrySet().stream()
                                                        .filter(e -> abxSet.contains(e.getKey()))
                                                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
                                }
                                if (pairMap != null) {
                                        pairMap = pairMap.entrySet().stream()
                                                        .filter(e -> abxSet.contains(e.getKey()))
                                                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
                                }
                        }

                        OrganismResistanceData filteredRow = OrganismResistanceData.builder()
                                        .organismName(orig.getOrganismName())
                                        .organismFamily(orig.getOrganismFamily())
                                        .totalIsolates(orig.getTotalIsolates())
                                        .resistancePercentages(resMap != null ? resMap : Collections.emptyMap())
                                        .pairStats(pairMap != null ? pairMap : Collections.emptyMap())
                                        .build();

                        filteredOrganisms.put(organismName, filteredRow);
                        totalIsolates += (orig.getTotalIsolates() != null ? orig.getTotalIsolates() : 0);
                }

                List<AntibioticClassData> filteredClasses = baseData.getAntibioticClasses();
                if (abxSet != null && filteredClasses != null) {
                        filteredClasses = filteredClasses.stream()
                                        .map(ac -> {
                                                List<String> matched = ac.getAntibiotics() != null
                                                                ? ac.getAntibiotics().stream().filter(abxSet::contains).toList()
                                                                : Collections.<String>emptyList();
                                                return AntibioticClassData.builder()
                                                                .className(ac.getClassName())
                                                                .antibiotics(matched)
                                                                .build();
                                        })
                                        .filter(ac -> !ac.getAntibiotics().isEmpty())
                                        .toList();
                }

                return AntibiogramData.builder()
                                .antibioticClasses(filteredClasses != null ? filteredClasses : Collections.emptyList())
                                .organismData(filteredOrganisms)
                                .totalIsolates(totalIsolates)
                                .build();
        }

    /**
     * Generates filtered antibiogram data based on provided organism and antibiotic filters.
     * If filters are null or empty, returns all data.
     *
     * @param organismFilter List of organism names to include (null for all)
     * @param antibioticFilter List of antibiotic names to include (null for all)
     * @return AntibiogramData containing filtered resistance percentages and antibiotic groupings
     */
        private AntibiogramData buildAntibiogram(List<String> organismFilter, List<String> antibioticFilter) {
        log.info("Generating antibiogram data with filters - organisms: {}, antibiotics: {}", organismFilter, antibioticFilter);

        List<AntibiogramFactViewRow> allFacts = factAmrRepository.findAllAntibiogramFactRows();

        if (allFacts.isEmpty()) {
            log.info("No AMR facts found in antibiogram materialized view");
            return AntibiogramData.builder()
                    .antibioticClasses(Collections.emptyList())
                    .organismData(Collections.emptyMap())
                    .totalIsolates(0)
                    .build();
        }

        List<AntibiogramFactViewRow> filteredFacts = allFacts;
        if (organismFilter != null && !organismFilter.isEmpty()) {
            filteredFacts = allFacts.stream()
                    .filter(fact -> organismFilter.contains(fact.getOrganismName()))
                    .collect(Collectors.toList());
        }

        if (antibioticFilter != null && !antibioticFilter.isEmpty()) {
            filteredFacts = filteredFacts.stream()
                    .filter(fact -> antibioticFilter.contains(fact.getAntibioticName()))
                    .collect(Collectors.toList());
        }

        if (filteredFacts.isEmpty()) {
            log.info("No AMR facts found matching the provided filters");
            return AntibiogramData.builder()
                    .antibioticClasses(Collections.emptyList())
                    .organismData(Collections.emptyMap())
                    .totalIsolates(0)
                    .build();
        }

        Map<String, Map<String, List<AntibiogramFactViewRow>>> factsByOrganismAndAntibiotic = filteredFacts.stream()
                .collect(Collectors.groupingBy(
                        AntibiogramFactViewRow::getOrganismName,
                        Collectors.groupingBy(AntibiogramFactViewRow::getAntibioticName)
                ));

        Map<String, OrganismResistanceData> organismData = new HashMap<>();
        int totalIsolates = 0;

        for (Map.Entry<String, Map<String, List<AntibiogramFactViewRow>>> entry : factsByOrganismAndAntibiotic.entrySet()) {
            String organismName = entry.getKey();
            Map<String, List<AntibiogramFactViewRow>> antibioticFacts = entry.getValue();

            Set<String> uniqueCultureOrders = antibioticFacts.values().stream()
                    .flatMap(List::stream)
                    .map(AntibiogramFactViewRow::getCultureOrderId)
                    .collect(Collectors.toSet());

            int organismTotalIsolates = uniqueCultureOrders.size();
            totalIsolates += organismTotalIsolates;

            Map<String, Double> resistancePercentages = new HashMap<>();
            Map<String, AntibioticPairStats> pairStats = new HashMap<>();

            for (Map.Entry<String, List<AntibiogramFactViewRow>> antibioticEntry : antibioticFacts.entrySet()) {
                String antibioticName = antibioticEntry.getKey();
                List<AntibiogramFactViewRow> facts = antibioticEntry.getValue();

                long resistantCount = facts.stream()
                        .filter(fact -> "Resistant".equalsIgnoreCase(fact.getSusceptibility()))
                        .count();

                double resistancePercentage = facts.isEmpty()
                        ? 0.0
                        : (double) resistantCount / facts.size() * 100.0;

                resistancePercentages.put(antibioticName, Math.round(resistancePercentage * 100.0) / 100.0);
                pairStats.put(antibioticName, AntibioticPairStats.builder()
                        .totalTested(facts.size())
                        .resistantCount((int) resistantCount)
                        .build());
            }

            organismData.put(organismName, OrganismResistanceData.builder()
                    .organismName(organismName)
                    .organismFamily(taxonomy.snapshot().pathogen(organismName).family())
                    .totalIsolates(organismTotalIsolates)
                    .resistancePercentages(resistancePercentages)
                    .pairStats(pairStats)
                    .build());
        }

        List<AntibioticClassData> antibioticClasses = generateAntibioticClasses(filteredFacts);

        return AntibiogramData.builder()
                .antibioticClasses(antibioticClasses)
                .organismData(organismData)
                .totalIsolates(totalIsolates)
                .build();
    }

    /**
     * Groups antibiotics by their antibiotic class.
     *
     * @param facts List of AMR facts to extract antibiotic information from
     * @return List of AntibioticClassData with antibiotics grouped by class
     */
    private List<AntibioticClassData> generateAntibioticClasses(List<AntibiogramFactViewRow> facts) {
        Map<String, Set<String>> antibioticsByClass = facts.stream()
                .collect(Collectors.groupingBy(
                        fact -> {
                            String antibioticClass = fact.getAntibioticClass();
                            return antibioticClass != null ? antibioticClass : "Unclassified";
                        },
                        Collectors.mapping(
                                AntibiogramFactViewRow::getAntibioticName,
                                Collectors.toCollection(TreeSet::new)
                        )
                ));

        return antibioticsByClass.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> AntibioticClassData.builder()
                        .className(entry.getKey())
                        .antibiotics(new ArrayList<>(entry.getValue()))
                        .build())
                .collect(Collectors.toList());
    }

        private boolean hasSelectionFilters(List<String> organismFilter, List<String> antibioticFilter) {
                return (organismFilter != null && !organismFilter.isEmpty())
                                || (antibioticFilter != null && !antibioticFilter.isEmpty());
        }

}