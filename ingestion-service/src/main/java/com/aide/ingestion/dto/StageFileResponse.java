package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StageFileResponse {
    private String stagedFileId;
    private String stagedFilePath;
    private String fileName;
    private long fileSizeBytes;
    private String message;
}

