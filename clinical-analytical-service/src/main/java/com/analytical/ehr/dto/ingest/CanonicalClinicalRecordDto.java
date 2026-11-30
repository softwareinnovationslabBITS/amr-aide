package com.analytical.ehr.dto.ingest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.OffsetDateTime;

/**
 * Canonical clinical record DTO for domain persistence.
 * Analytical service receives clean, normalized clinical encounters and saves directly.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CanonicalClinicalRecordDto {
    private String jobId;
    private String site;
    private String cultureOrderId;
    private String patientId;
    private String organism; // Canonical organism name
    private String species;
    private String genus;
    private String family;
    private String antibiotic; // Canonical drug name
    private String antibioticClass;
    private String awareClassification;
    private String susceptibility; // RESISTANT, INTERMEDIATE, SUSCEPTIBLE
    private String ward; // IP, OP, ICU, ER
    private Integer age;
    private String ageGroup;
    private OffsetDateTime ageObservedAt;
    private String gender;
    private String cultureDescription;
    private Integer resistantTimeToCulture;
    private Boolean hadSameClassExposure;
    private Integer minDaysSameClass;
    private Boolean hadDiffClassExposure;
    private Integer minDaysDiffClass;
    private Boolean hadPriorSameOrganism;
    private Integer minDaysPriorSameOrganism;
    private Boolean hadPriorDiffOrganism;
    private Integer minDaysPriorDiffOrganism;
    private OffsetDateTime resultObservedAt;
    private Boolean resultIsPreliminary;
    private String loadedBy;
}
