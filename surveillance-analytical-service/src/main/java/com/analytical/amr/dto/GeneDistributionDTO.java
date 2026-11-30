package com.analytical.amr.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * DTO for genomic resistance determinants and carbapenemases.
 *
 * @author vishrut.bhushan
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeneDistributionDTO implements Serializable {
    private String geneName;
    private String geneFamily;
    private Long detectionCount;
    private Double percentage;
}

