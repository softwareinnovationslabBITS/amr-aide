package com.analytical.ehr.controller;

import com.analytical.ehr.dto.AntibiogramFilterRequest;
import com.analytical.ehr.dto.DistributionSummary;
import com.analytical.ehr.dto.ResistanceSummary;
import com.analytical.ehr.service.EhrSummaryService;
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
 * REST controller for EHR resistance summary charts.
 */
@RestController
@RequestMapping("/api/clinical/summary")
@RequiredArgsConstructor
@Slf4j
public class EhrSummaryController {

    private final EhrSummaryService ehrSummaryService;

    @GetMapping("/ward")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<ResistanceSummary>> getWardSummary(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("Ward resistance summary requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getWardSummary(organisms, antibiotics));
    }

    @GetMapping("/age-group")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<ResistanceSummary>> getAgeGroupSummary(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("Age group resistance summary requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getAgeSummary(organisms, antibiotics));
    }

    @GetMapping("/ward-distribution")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<DistributionSummary>> getWardDistribution(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("Ward distribution requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getWardDistribution(organisms, antibiotics));
    }

    @GetMapping("/age-distribution")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<DistributionSummary>> getAgeDistribution(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("Age group distribution requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getAgeDistribution(organisms, antibiotics));
    }

    @GetMapping("/aware")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<ResistanceSummary>> getAwareSummary(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("AWaRe summary requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getAwareSummary(organisms, antibiotics));
    }

    @GetMapping("/culture-sources")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<ResistanceSummary>> getCultureSourceSummary(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("Culture source summary requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getCultureSourceSummary(organisms, antibiotics));
    }

    @GetMapping("/stay-duration")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<ResistanceSummary>> getStayDurationSummary(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("Stay duration summary requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getStayDurationSummary(organisms, antibiotics));
    }

    @GetMapping("/mdr-spectrum")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<DistributionSummary>> getMdrSummary(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("MDR spectrum summary requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getMdrSummary(organisms, antibiotics));
    }

    @GetMapping("/mdr")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<DistributionSummary>> getMdrAliasSummary(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        return getMdrSummary(filterRequest);
    }

    @GetMapping("/gender-resistance")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<ResistanceSummary>> getGenderResistance(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("Gender resistance summary requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getGenderResistance(organisms, antibiotics));
    }

    @GetMapping("/gender-distribution")
    @PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
    public ResponseEntity<List<DistributionSummary>> getGenderDistribution(
            @ModelAttribute AntibiogramFilterRequest filterRequest) {
        List<String> organisms = normalizeFilter(filterRequest != null ? filterRequest.getOrganisms() : null);
        List<String> antibiotics = normalizeFilter(filterRequest != null ? filterRequest.getAntibiotics() : null);

        log.info("Gender distribution requested: organisms={}, antibiotics={}", organisms, antibiotics);
        return ResponseEntity.ok(ehrSummaryService.getGenderDistribution(organisms, antibiotics));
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
