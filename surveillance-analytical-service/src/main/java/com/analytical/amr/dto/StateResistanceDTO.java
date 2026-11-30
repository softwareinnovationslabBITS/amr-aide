package com.analytical.amr.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StateResistanceDTO implements Serializable {
    private String stateCode;
    private String stateName;
    private String antibiotic;
    private String pathogen;
    private Integer year;
    private Double resistancePercentage;
    private Long totalPairs;
    private Long resistantCount;
    private Long intermediateCount;
    private Long susceptibleCount;
}
