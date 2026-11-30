package com.analytical.ehr.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * DTO representing resistance data for a specific organism.
 * Contains total isolates and resistance percentages for each antibiotic.
 *
 * @author prithvish
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrganismResistanceData {

    /**
     * Name of the organism
     */
    private String organismName;

    /**
     * Taxonomic family derived from organism name.
     */
    private String organismFamily;

    /**
     * Total number of isolates tested for this organism
     */
    private Integer totalIsolates;

    /**
     * Map of antibiotic name to resistance percentage (0.0 to 100.0)
     * Only includes antibiotics that were tested against this organism
     */
    private Map<String, Double> resistancePercentages;

    /**
     * Map of antibiotic name to pair-level tested/resistant counts.
     */
    private Map<String, AntibioticPairStats> pairStats;
}