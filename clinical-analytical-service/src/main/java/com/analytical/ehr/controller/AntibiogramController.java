package com.analytical.ehr.controller;

import com.analytical.ehr.dto.AntibiogramData;
import com.analytical.ehr.dto.AntibiogramFilterRequest;
import com.analytical.ehr.service.AntibiogramService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Collections;
import java.util.List;

/**
 * REST controller for antibiogram data endpoints.
 * Provides resistance percentage data organized by organism and antibiotic class.
 *
 * @author prithvish
 */
@RestController
@RequestMapping("/api/clinical/antibiogram")
@RequiredArgsConstructor
@Slf4j
public class AntibiogramController {

    private final AntibiogramService antibiogramService;

    /**
     * Returns antibiogram data with resistance percentages.
     * Supports filtering by organisms and antibiotics.
     * Data is structured as:
     * - Rows: Organisms (filtered if specified)
     * - Columns: Antibiotics grouped by class (filtered if specified)
     * - Values: Resistance percentages (0.0-100.0)
     * - First column: Total isolates per organism
     *
     * @param filterRequest Filter request with organism and antibiotic lists
     * @return AntibiogramData containing filtered resistance percentages and antibiotic groupings
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<AntibiogramData> getAntibiogram(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {

        List<String> organismFilter = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibioticFilter = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("Received request for antibiogram data with filters - organisms: {}, antibiotics: {}", organismFilter, antibioticFilter);

        try {
            AntibiogramData data = antibiogramService.generateAntibiogram(organismFilter, antibioticFilter);
            log.info("Successfully generated filtered antibiogram data with {} organisms and {} antibiotic classes",
                    data.getOrganismData().size(), data.getAntibioticClasses().size());

            return ResponseEntity.ok(data);

        } catch (Exception e) {
            log.error("Error generating antibiogram data", e);
            return ResponseEntity.ok(
                AntibiogramData.builder()
                    .antibioticClasses(java.util.Collections.emptyList())
                    .organismData(java.util.Collections.emptyMap())
                    .totalIsolates(0)
                    .build()
            );
        }
    }

    private List<String> normalizeFilter(List<String> input) {
        if (input == null || input.isEmpty()) {
            return Collections.emptyList();
        }
        return input.stream()
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }
}