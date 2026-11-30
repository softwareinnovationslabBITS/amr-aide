package com.analytical.amr.controller;

import com.analytical.amr.dto.CategoryCountDTO;
import com.analytical.amr.dto.ChartFilterDTO;
import com.analytical.amr.dto.GeneDistributionDTO;
import com.analytical.amr.dto.ResistanceTrendDTO;
import com.analytical.amr.dto.ResistanceCategoryDTO;
import com.analytical.amr.service.ChartService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for chart data endpoints.
 *
 * @author vishrut.bhushan
 * @version 1.2
 */
@RestController
@RequestMapping("/api/surveillance/charts")
@RequiredArgsConstructor
@Slf4j
public class ChartController {

    private final ChartService chartService;

    /** Returns filtered resistance trend data over time. */
    @PostMapping("/resistance-trend/filter")
    public ResponseEntity<List<ResistanceTrendDTO>> getFilteredResistanceTrend(
            @RequestBody ChartFilterDTO filters) {
        log.info("Resistance trend requested: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());

        List<ResistanceTrendDTO> data;
        if (hasFilters(filters)) {
            data = chartService.getFilteredResistanceTrendNonCached(filters);
        } else {
            data = chartService.getFilteredResistanceTrendCached();
        }
        return ResponseEntity.ok(data);
    }

    /** Returns filtered specimen source distribution counts. */
    @PostMapping("/source-distribution/filter")
    public ResponseEntity<List<CategoryCountDTO>> getFilteredSourceDistribution(
            @RequestBody ChartFilterDTO filters) {
        log.info("Source distribution requested: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());

        List<CategoryCountDTO> data;
        if (hasFilters(filters)) {
            data = chartService.getFilteredSourceDistributionNonCached(filters);
        } else {
            data = chartService.getFilteredSourceDistributionCached();
        }
        return ResponseEntity.ok(data);
    }

    /** Returns filtered age group distribution counts. */
    @PostMapping("/age-distribution/filter")
    public ResponseEntity<List<CategoryCountDTO>> getFilteredAgeDistribution(
            @RequestBody ChartFilterDTO filters) {
        log.info("Age distribution requested: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());

        List<CategoryCountDTO> data;
        if (hasFilters(filters)) {
            data = chartService.getFilteredAgeDistributionNonCached(filters);
        } else {
            data = chartService.getFilteredAgeDistributionCached();
        }
        return ResponseEntity.ok(data);
    }

    /** Returns filtered source resistance rates. */
    @PostMapping("/source-resistance/filter")
    public ResponseEntity<List<ResistanceCategoryDTO>> getFilteredSourceResistanceRates(
            @RequestBody ChartFilterDTO filters) {
        log.info("Source resistance rates requested: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());

        List<ResistanceCategoryDTO> data;
        if (hasFilters(filters)) {
            data = chartService.getFilteredSourceResistanceRatesNonCached(filters);
        } else {
            data = chartService.getFilteredSourceResistanceRatesCached();
        }
        return ResponseEntity.ok(data);
    }

    /** Returns filtered age-group resistance rates. */
    @PostMapping("/age-resistance/filter")
    public ResponseEntity<List<ResistanceCategoryDTO>> getFilteredAgeResistanceRates(
            @RequestBody ChartFilterDTO filters) {
        log.info("Age resistance rates requested: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());

        List<ResistanceCategoryDTO> data;
        if (hasFilters(filters)) {
            data = chartService.getFilteredAgeResistanceRatesNonCached(filters);
        } else {
            data = chartService.getFilteredAgeResistanceRatesCached();
        }
        return ResponseEntity.ok(data);
    }

    /** Returns filtered resistance distribution by patient type. */
    @PostMapping("/patient-type-distribution/filter")
    public ResponseEntity<List<ResistanceCategoryDTO>> getFilteredPatientTypeDistribution(
            @RequestBody ChartFilterDTO filters) {
        log.info("Patient type distribution requested: antibioticClasses={}, pathogenGenus={}, countries={}",
            filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());

        List<ResistanceCategoryDTO> data;
        if (hasFilters(filters)) {
            data = chartService.getFilteredPatientTypeDistributionNonCached(filters);
        } else {
            data = chartService.getFilteredPatientTypeDistributionCached();
        }
        return ResponseEntity.ok(data);
    }

    /** Returns filtered WHO AWaRe classification distribution. */
    @PostMapping("/aware/filter")
    public ResponseEntity<List<ResistanceCategoryDTO>> getFilteredAwareDistribution(
            @RequestBody ChartFilterDTO filters) {
        log.info("AWaRe distribution requested: antibioticClasses={}, pathogenGenus={}, countries={}",
                filters.getAntibioticClasses(), filters.getPathogenGenus(), filters.getCountries());

        List<ResistanceCategoryDTO> data;
        if (hasFilters(filters)) {
            data = chartService.getFilteredAwareDistributionNonCached(filters);
        } else {
            data = chartService.getFilteredAwareDistributionCached();
        }
        return ResponseEntity.ok(data);
    }

    /** Returns filtered detected genomic resistance genes. */
    @PostMapping("/genes/filter")
    public ResponseEntity<List<GeneDistributionDTO>> getFilteredGeneDistribution(
            @RequestBody ChartFilterDTO filters) {
        log.info("Gene distribution requested: pathogenGenus={}, countries={}",
                filters.getPathogenGenus(), filters.getCountries());

        List<GeneDistributionDTO> data;
        if (hasFilters(filters)) {
            data = chartService.getFilteredGeneDistributionNonCached(filters);
        } else {
            data = chartService.getFilteredGeneDistributionCached();
        }
        return ResponseEntity.ok(data);
    }

    private boolean hasFilters(ChartFilterDTO filter) {
        if (filter == null)
            return false;
        boolean hasAntibioticClasses = filter.getAntibioticClasses() != null && !filter.getAntibioticClasses().isEmpty();
        boolean hasPathogenGenus = filter.getPathogenGenus() != null && !filter.getPathogenGenus().isEmpty();
        boolean hasCountries = filter.getCountries() != null && !filter.getCountries().isEmpty();
        return hasAntibioticClasses || hasPathogenGenus || hasCountries;
    }
}
