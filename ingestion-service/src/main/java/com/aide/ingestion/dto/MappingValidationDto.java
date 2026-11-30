package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MappingValidationDto {
    private boolean passed;
    private String summary;
    @Builder.Default
    private List<String> missingFields = new ArrayList<>();
    private int unmatchedJoins;
    private int rejectedRecords;
}
