package com.analytical.amr.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * DTO for resistance trend over time (line chart).
 *
 * @author vishrut.bhushan
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResistanceTrendDTO implements Serializable {
    private Integer year;
    private Double resistanceRate;
    private Double susceptibilityRate;
    private Long totalSamples;
}
