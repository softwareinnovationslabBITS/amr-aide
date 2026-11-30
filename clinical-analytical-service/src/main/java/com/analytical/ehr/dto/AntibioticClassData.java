package com.analytical.ehr.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO representing an antibiotic class with its associated antibiotics.
 *
 * @author prithvish
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AntibioticClassData {

    /**
     * Name of the antibiotic class (e.g., "Beta-lactams", "Aminoglycosides")
     */
    private String className;

    /**
     * List of antibiotic names in this class
     */
    private List<String> antibiotics;
}