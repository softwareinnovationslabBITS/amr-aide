package com.analytical.ehr.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for distribution charts by category.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DistributionSummary {
    private String category;
    private Long totalCount;
    private Double percentage;
}
