package com.analytical.ehr.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResistanceSummary {
    private String category;
    private Long totalCount;
    private Long resistantCount;
    private Long susceptibleCount;
    private Long intermediateCount;
    private Double resistanceRate;
}
