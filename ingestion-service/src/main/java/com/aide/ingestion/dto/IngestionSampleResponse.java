package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionSampleResponse {
    private String stagedFilePath;
    private String stagedFileId;
    private String fileName;
    private String domain;
    private String fingerprint;
    private String mappingApprovalId;
    private String matchedTemplateId;
    private String matchedTemplateName;
    private boolean isAutoMatched;
    private String transformerScript;
    private MappingPlanDto mappingPlan;
    private int sampleRowsCount;
    @Builder.Default private List<Map<String, Object>> previewRows = new ArrayList<>();
    private String explanation;
    private String previewFeedback;
    private FileProfileDto fileProfile;
    private AgentContextInfoDto contextInfo;
    private boolean needsUserGuidance;
    private String diagnosticAlert;

    @Builder.Default
    private Map<String, String> candidateSuggestions = new java.util.LinkedHashMap<>();

    @Builder.Default private List<String> validationErrors = new ArrayList<>();
}
