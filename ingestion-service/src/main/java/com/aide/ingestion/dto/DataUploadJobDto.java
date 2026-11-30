package com.aide.ingestion.dto;

import com.aide.ingestion.entity.UploadStatus;
import com.aide.ingestion.entity.UploadType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DataUploadJobDto {
    private UUID id;
    private UploadType type;
    private UploadStatus status;
    private String fileName;
    private String fileType;
    private String uploadUser;
    private LocalDateTime uploadDate;
    private LocalDateTime uploadedDate;
    private Integer processedRows;
    private Integer mappedRows;
    private Integer failedRows;
    private Integer totalRows;
    private Integer discardedRows;
    private Integer rejectedRows;
    private Integer publishedRows;
    private Integer insertedRows;
    private Integer duplicateRows;
    private Integer deliveryFailedRows;
    private Double completion;
    private Boolean isActive;
    private String updatedUser;
    private LocalDateTime updatedDate;
    private LocalDateTime lastUpdatedDate;
}

