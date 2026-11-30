package com.analytical.amr.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * DTO for resistance/susceptibility breakdowns by category.
 *
 * @author vishrut.bhushan
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResistanceCategoryDTO implements Serializable {
    private String category;
    private Long totalSamples;
    private Long resistantCount;
    private Long susceptibleCount;
    private Double resistanceRate;
    private Double susceptibilityRate;
}
