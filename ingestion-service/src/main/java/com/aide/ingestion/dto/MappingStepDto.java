package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.LinkedHashMap;
import java.util.Map;

/** One allowlisted deterministic operation in a mapping plan. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MappingStepDto {
    private String operation;
    private String source;
    private String target;
    @Builder.Default
    private Map<String, Object> options = new LinkedHashMap<>();
}
