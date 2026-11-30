package com.analytical.ehr.controller;

import com.analytical.ehr.dto.AntibiogramFilterRequest;
import com.analytical.ehr.dto.ScatterPoint;
import com.analytical.ehr.service.ScatterPlotService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;

/**
 * Controller exposing scatter plot data for prior antibiotic exposure and susceptibility.
 */
@RestController
@RequestMapping("/api/clinical/scatter")
@RequiredArgsConstructor
@Slf4j
public class ScatterPlotController {

    private final ScatterPlotService scatterPlotService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<ScatterPoint>> getScatterData(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);
        log.info("Requesting scatter plot data for organisms={} antibiotics={}", organisms, antibiotics);
        try {
            List<ScatterPoint> points = scatterPlotService.getScatterByFilters(organisms, antibiotics);
            return ResponseEntity.ok(points);
        } catch (Exception e) {
            log.warn("Error fetching scatter data for organisms={} antibiotics={}, returning empty list", organisms, antibiotics, e);
            return ResponseEntity.ok(Collections.emptyList());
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
