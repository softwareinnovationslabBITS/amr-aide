package com.analytical.ehr.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for scatter plot points returned by the EHR exposure/susceptibility endpoint.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScatterPoint {

    /**
     * Prior antibiotic exposure duration in days (min_days_same_class).
     */
    private Integer x;

    /**
     * Resistance rate (%) for the given x bucket.
     */
    private Double y;

    /**
     * Total isolates contributing to this point.
     */
    private Integer totalCount;

    /**
     * Resistant isolates contributing to this point.
     */
    private Integer resistantCount;

    /**
     * Exposure type for the point (same|different).
     */
    private String exposureType;

    /**
     * Exposure group for the point (antibiotic|organism).
     */
    private String exposureGroup;
}
