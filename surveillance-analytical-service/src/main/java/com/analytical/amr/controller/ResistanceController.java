package com.analytical.amr.controller;

import com.analytical.amr.dto.CountryResistanceDTO;
import com.analytical.amr.dto.ResistanceFilterDTO;
import com.analytical.amr.dto.StateResistanceDTO;
import com.analytical.amr.service.ResistanceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller for serving resistance data to the frontend world map.
 *
 * @author vishrut.bhushan
 * @version 3.0
 */
@RestController
@RequestMapping("/api/surveillance/data/resistance")
@RequiredArgsConstructor
@Slf4j
public class ResistanceController {

    private final ResistanceService resistanceService;

    /** Returns country-level resistance data for the world map. */
    @PostMapping("/map")
    public ResponseEntity<List<CountryResistanceDTO>> getResistanceMap(
            @RequestBody ResistanceFilterDTO filter) {
        log.info("Map data requested: antibioticClasses={}, pathogenGenus={}, years={}, type={}",
            filter.getAntibioticClasses(), filter.getPathogenGenus(), filter.getYears(), filter.getType());

        List<CountryResistanceDTO> data;
        if (hasFilters(filter)) {
            data = resistanceService.getCountryResistanceDataNonCached(filter);
        } else {
            data = resistanceService.getCountryResistanceDataCached(filter);
        }
        return ResponseEntity.ok(data);
    }

    /** Returns state-level resistance data for the US map. */
    @PostMapping("/states")
    public ResponseEntity<List<StateResistanceDTO>> getResistanceMapForStates(
            @RequestBody ResistanceFilterDTO filter) {
        log.info("State map data requested: antibioticClasses={}, pathogenGenus={}, years={}, type={}",
            filter.getAntibioticClasses(), filter.getPathogenGenus(), filter.getYears(), filter.getType());

        List<StateResistanceDTO> data;
        if (hasFilters(filter)) {
            data = resistanceService.getStateResistanceDataNonCached(filter);
        } else {
            data = resistanceService.getStateResistanceDataCached(filter);
        }
        return ResponseEntity.ok(data);
    }

    private boolean hasFilters(ResistanceFilterDTO filter) {
        if (filter == null)
            return false;
        boolean hasAntibioticClasses = filter.getAntibioticClasses() != null && !filter.getAntibioticClasses().isEmpty();
        boolean hasPathogenGenus = filter.getPathogenGenus() != null && !filter.getPathogenGenus().isEmpty();
        boolean hasYears = filter.getYears() != null && !filter.getYears().isEmpty();
        return hasAntibioticClasses || hasPathogenGenus || hasYears;
    }
}
