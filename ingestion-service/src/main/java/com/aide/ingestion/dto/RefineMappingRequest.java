package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefineMappingRequest {
    private String domain;
    private String currentScript;
    private MappingPlanDto mappingPlan;
    private String userInstruction;
    private String stagedFilePath;
    private List<String> headers;
    private List<Map<String, Object>> sampleRows;
    private List<String> fileList;
    private boolean multiFileZip;
    private FileProfileDto fileProfile;
}

