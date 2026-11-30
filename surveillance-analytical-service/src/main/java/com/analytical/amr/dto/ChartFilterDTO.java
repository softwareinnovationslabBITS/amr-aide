package com.analytical.amr.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO for chart filter parameters (antibiotic classes, pathogen genera, and countries).
 *
 * @author vishrut.bhushan
 * @version 1.1
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChartFilterDTO {
    private List<String> antibioticClasses;
    private List<String> pathogenGenus;
    private List<String> countries;

    /** Converts the antibiotic classes list to a String array for native query binding. */
    public String[] getAntibioticClassesArray() {
        return antibioticClasses != null && !antibioticClasses.isEmpty()
                ? antibioticClasses.toArray(new String[0])
                : new String[0];
    }

    /** Converts the pathogen genus list to a String array for native query binding. */
    public String[] getPathogenGenusArray() {
        return pathogenGenus != null && !pathogenGenus.isEmpty()
                ? pathogenGenus.toArray(new String[0])
                : new String[0];
    }

    /** Converts the country list to a String array for native query binding. */
    public String[] getCountriesArray() {
        return countries != null && !countries.isEmpty()
                ? countries.toArray(new String[0])
                : new String[0];
    }

}
