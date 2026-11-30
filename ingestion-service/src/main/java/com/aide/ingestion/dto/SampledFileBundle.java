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
public class SampledFileBundle {
    private String stagedFilePath;
    private String fileName;
    private String domain;
    private String fingerprint;
    private boolean isMultiFileZip;
    @Builder.Default private List<String> fileList = new ArrayList<>();

    @Builder.Default
    private Map<String, List<String>> headersByFile = new java.util.LinkedHashMap<>();

    @Builder.Default private List<String> headers = new ArrayList<>();
    @Builder.Default private List<Map<String, Object>> sampleRows = new ArrayList<>();
    private FileProfileDto fileProfile;
    private MappingPlanDto sourcePlan;
}
