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
public class FileProfileDto {
    private MappingPlanDto sourcePlan;
    private String fileName;
    private long fileSizeBytes;
    private long totalRows;
    private boolean sampled;
    private int columnCount;
    private int previewRowsCount;
    @Builder.Default private List<ColumnProfileDto> columns = new ArrayList<>();
    @Builder.Default private List<Map<String, Object>> sampleRows = new ArrayList<>();
    @Builder.Default private List<String> fileList = new ArrayList<>();

    @Builder.Default
    private Map<String, List<String>> headersByFile = new java.util.LinkedHashMap<>();

    private boolean isMultiFileZip;
    @Builder.Default private Map<String, Object> parserSettings = new java.util.LinkedHashMap<>();
}
