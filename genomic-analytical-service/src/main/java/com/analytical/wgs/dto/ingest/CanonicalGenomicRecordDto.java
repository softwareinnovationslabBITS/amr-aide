package com.analytical.wgs.dto.ingest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Canonical genomic record DTO for WGS analytical ingestion.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CanonicalGenomicRecordDto {
    private String isolateId;
    private String sampleId;
    private String organism;
    private String gene;
    private String drugClass;
    private Double coverage;
    private Double identity;
    private String resistanceProfile;
    private String jobId;
}
