package com.analytical.amr.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO for resistance filter parameters from frontend requests.
 *
 * @author vishrut.bhushan
 * @version 1.1
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResistanceFilterDTO {
    private List<String> antibioticClasses;
    private List<String> pathogenGenus;
    private List<Integer> years;
    private String type; // "resistance" or "susceptibility"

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

    /** Converts the years list to an Integer array for native query binding. */
    public Integer[] getYearsArray() {
        return years != null && !years.isEmpty()
                ? years.toArray(new Integer[0])
                : new Integer[0];
    }
}
