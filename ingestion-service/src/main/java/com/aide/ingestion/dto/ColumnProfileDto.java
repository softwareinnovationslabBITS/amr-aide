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
public class ColumnProfileDto {
    private String name;
    private String inferredType;
    private long totalRows;
    private long nullCount;
    private double nullPercentage;
    private String min;
    private String max;
    private long distinctCount;
    @Builder.Default
    private List<String> sampleDistinctValues = new ArrayList<>();
}

