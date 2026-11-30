package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobProgressMessage {
    private String jobId;
    private String status;
    private Integer processedRows;
    private Integer mappedRows;
    private Integer failedRows;
    private Integer rejectedRows;
    private Integer discardedRows;
    private Integer totalRows;
    private Double completion;
    private String traceId;
}

