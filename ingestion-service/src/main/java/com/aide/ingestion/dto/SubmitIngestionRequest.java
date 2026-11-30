package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubmitIngestionRequest {
    private String stagedFilePath;
    private String mappingApprovalId;
    private String fileName;
    private String domain; // SURVEILLANCE, CLINICAL, GENOMIC
    private String templateId;
    private String templateName;
    private String transformerScript;
    private MappingPlanDto mappingPlan;
    private Boolean saveAsTemplate;
    private String uploadedBy;
    private String userId;
    private String userEmail;
    private String userRole;
    private Integer totalRows;
}

