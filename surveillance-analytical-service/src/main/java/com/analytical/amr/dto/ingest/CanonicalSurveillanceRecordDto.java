package com.analytical.amr.dto.ingest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Canonical surveillance record DTO for domain persistence.
 * Pure canonical representation produced by the Ingestion Service.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CanonicalSurveillanceRecordDto {
    private String isolateId;
    private String species;
    private String genus;
    private String family;
    private String country;
    private String state;
    private String gender; // MALE, FEMALE, OTHER, UNKNOWN
    private Integer age;
    private String ageGroup;
    private Integer year;
    private String specialty;
    private String source;
    private String patientType; // INPATIENT, OUTPATIENT, UNKNOWN
    private String phenotype;
    private String study;
    private UUID sourceUploadId;
    private String createdBy;

    @Builder.Default
    private List<CanonicalAntibioticResultDto> results = new ArrayList<>();

    @Builder.Default
    private List<CanonicalGeneDto> genes = new ArrayList<>();
}
