package com.analytical.amr.service;

import com.analytical.amr.dto.CountryResistanceDTO;
import com.analytical.amr.dto.ResistanceFilterDTO;
import com.analytical.amr.dto.StateResistanceDTO;
import com.analytical.amr.repository.AntibioticResultRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Service to process AMR resistance data for map visualizations.
 *
 * @author vishrut.bhushan
 * @version 3.0
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ResistanceService {

    private final AntibioticResultRepository antibioticResultRepository;

    /** Returns cached country-level resistance data for the given filter type. */
    @Cacheable(value = "countryResistanceAll", key = "#filter.type", unless = "#result == null || #result.isEmpty()")
    public List<CountryResistanceDTO> getCountryResistanceDataCached(ResistanceFilterDTO filter) {
        if (hasSelectionFilters(filter)) {
            throw new IllegalArgumentException("Cached country resistance endpoint supports only no-filter requests");
        }
        log.info("Computing and caching country resistance data for type={}", filter.getType());
        return buildCountryResistanceData(filter, true);
    }

    /** Computes country-level resistance data without caching. */
    public List<CountryResistanceDTO> getCountryResistanceDataNonCached(ResistanceFilterDTO filter) {
        log.info(
            "Computing country resistance data with filters: antibioticClasses={}, pathogenGenus={}, years={}, type={}",
            filter.getAntibioticClasses(), filter.getPathogenGenus(), filter.getYears(), filter.getType());
        return buildCountryResistanceData(filter, false);
    }

    private List<CountryResistanceDTO> buildCountryResistanceData(ResistanceFilterDTO filter, boolean useMaterializedView) {
        String interpretation = "resistance".equalsIgnoreCase(filter.getType()) ? "RESISTANT" : "SUSCEPTIBLE";

        List<Object[]> rows = useMaterializedView
                ? antibioticResultRepository.findCountryResistanceCached(interpretation)
                : antibioticResultRepository.findCountryResistance(
                filter.getAntibioticClassesArray(),
                    filter.getPathogenGenusArray(),
                    filter.getYearsArray(),
                    interpretation);

        if (useMaterializedView && rows.isEmpty()) {
            log.info("Country materialized view returned no rows for no-filter request.");
        }

        List<CountryResistanceDTO> result = new ArrayList<>();
        for (Object[] row : rows) {
            Double resistancePercentage = parseDouble(row[5]);
            result.add(new CountryResistanceDTO(
                    (String) row[0], (String) row[1], (String) row[2],
                    (String) row[3], (Integer) row[4], resistancePercentage,
                    parseLong(row[6]), parseLong(row[7]), parseLong(row[8]), parseLong(row[9])));
        }
        return result;
    }

    /** Returns cached state-level resistance data for the given filter type. */
    @Cacheable(value = "stateResistanceAll", key = "#filter.type", unless = "#result == null || #result.isEmpty()")
    public List<StateResistanceDTO> getStateResistanceDataCached(ResistanceFilterDTO filter) {
        if (hasSelectionFilters(filter)) {
            throw new IllegalArgumentException("Cached state resistance endpoint supports only no-filter requests");
        }
        log.info("Computing and caching state resistance data for type={}", filter.getType());
        return buildStateResistanceData(filter, true);
    }

    /** Computes state-level resistance data without caching. */
    public List<StateResistanceDTO> getStateResistanceDataNonCached(ResistanceFilterDTO filter) {
        log.info(
            "Computing state resistance data with filters: antibioticClasses={}, pathogenGenus={}, years={}, type={}",
            filter.getAntibioticClasses(), filter.getPathogenGenus(), filter.getYears(), filter.getType());
        return buildStateResistanceData(filter, false);
    }

    private List<StateResistanceDTO> buildStateResistanceData(ResistanceFilterDTO filter, boolean useMaterializedView) {
        String interpretation = "resistance".equalsIgnoreCase(filter.getType()) ? "RESISTANT" : "SUSCEPTIBLE";

        List<Object[]> rows = useMaterializedView
                ? antibioticResultRepository.findStateResistanceCached(interpretation)
                : antibioticResultRepository.findStateResistance(
                filter.getAntibioticClassesArray(),
                    filter.getPathogenGenusArray(),
                    filter.getYearsArray(),
                    interpretation);

        if (useMaterializedView && rows.isEmpty()) {
            log.info("State materialized view returned no rows for no-filter request.");
        }

        List<StateResistanceDTO> result = new ArrayList<>();
        for (Object[] row : rows) {
            Double resistancePercentage = parseDouble(row[5]);
            result.add(new StateResistanceDTO(
                    (String) row[0], (String) row[1], (String) row[2],
                    (String) row[3], (Integer) row[4], resistancePercentage,
                    parseLong(row[6]), parseLong(row[7]), parseLong(row[8]), parseLong(row[9])));
        }
        return result;
    }

    private Double parseDouble(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException e) {
                log.warn("Non-numeric percentage value: {}", value);
            }
        }
        return null;
    }

    private Long parseLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String) {
            try {
                return Long.parseLong((String) value);
            } catch (NumberFormatException e) {
                log.warn("Non-numeric count value: {}", value);
            }
        }
        return 0L;
    }

    private boolean hasSelectionFilters(ResistanceFilterDTO filter) {
        if (filter == null) {
            return false;
        }
        return (filter.getAntibioticClasses() != null && !filter.getAntibioticClasses().isEmpty())
            || (filter.getPathogenGenus() != null && !filter.getPathogenGenus().isEmpty())
            || (filter.getYears() != null && !filter.getYears().isEmpty());
    }
}
