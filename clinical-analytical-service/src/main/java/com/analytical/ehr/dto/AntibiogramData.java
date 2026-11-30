package com.analytical.ehr.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * DTO for antibiogram data response.
 * Contains organisms as rows, antibiotics grouped by class as columns,
 * with resistance percentages as values.
 *
 * @author prithvish
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AntibiogramData {

    /**
     * List of antibiotic classes, each containing their antibiotics
     */
    private List<AntibioticClassData> antibioticClasses;

    /**
     * Map of organism name to its resistance data
     */
    private Map<String, OrganismResistanceData> organismData;

    /**
     * Total number of unique isolates across all data
     */
    private Integer totalIsolates;
}