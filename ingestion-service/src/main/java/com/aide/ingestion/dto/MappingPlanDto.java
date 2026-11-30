package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Versioned, serializable mapping contract shared by preview and ingestion. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MappingPlanDto {
    @Builder.Default private int version = 1;
    private String sourceFingerprint;
    private String drivingFile;
    @Builder.Default private Map<String, FieldSource> fieldSources = new LinkedHashMap<>();
    @Builder.Default private Map<String, Object> parserSettings = new LinkedHashMap<>();
    @Builder.Default private List<MappingStepDto> steps = new ArrayList<>();
    @Builder.Default private List<MappingJoinDto> joins = new ArrayList<>();

    /** Optional sandboxed Groovy extension, run after the declarative steps. */
    private String transformerScript;

    private MappingValidationDto validation;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldSource {
        private String relation;
        private String column;
    }
}
