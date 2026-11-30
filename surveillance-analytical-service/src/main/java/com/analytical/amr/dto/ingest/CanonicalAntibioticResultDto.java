package com.analytical.amr.dto.ingest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Antibiotic susceptibility result within a canonical surveillance record.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CanonicalAntibioticResultDto {
    private String antibiotic;
    private String mic;
    private String interpretation; // RESISTANT, INTERMEDIATE, SUSCEPTIBLE
    private String antibioticClass;
    private String awareClassification;
}
