package com.analytical.amr.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * DTO for resistance rate per country for the frontend map.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CountryResistanceDTO implements Serializable {
    private String countryCode;
    private String countryName;
    private String antibiotic;
    private String pathogen;
    private Integer year;
    private Double resistancePercentage;
    private Long totalPairs;
    private Long resistantCount;
    private Long intermediateCount;
    private Long susceptibleCount;
}
