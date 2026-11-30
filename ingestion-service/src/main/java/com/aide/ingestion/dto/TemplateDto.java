package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TemplateDto {
    private String templateId;
    private String domain;
    private String displayName;
    private String description;
    private String fingerprint;
    private String transformerCode;
    private MappingPlanDto mappingPlan;
    private Integer usageCount;
    private Boolean isApproved;
    private LocalDateTime updatedAt;
}

