package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentContextInfoDto {
    private String domain;
    private int detectedColumnsCount;
    private List<String> detectedColumns;
    private String referenceTemplateName;
    private String referenceTemplateId;
    private int selfRepairAttempts;
    private boolean sandboxValidationPassed;
    private List<String> taxonomyGrounding;
    private List<String> targetCanonicalTables;
    private String generationMode;
}
