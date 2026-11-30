package com.aide.ingestion.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "data_upload_jobs")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DataUploadJob {

    @Id
    @Column(columnDefinition = "uuid", updatable = false, nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UploadType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UploadStatus status;

    @Column(nullable = false)
    private String fileName;

    @Column(nullable = false)
    private String fileType;

    @Column(nullable = false)
    private String filePath;

    @Column(nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String columnMapping = "{}";

    @Column(nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String parserConfig = "{}";

    @Column(nullable = false)
    @Builder.Default
    private Integer processedRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer mappedRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer failedRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer discardedRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer rejectedRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer publishedRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer insertedRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer duplicateRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer deliveryFailedRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer totalRows = 0;

    @Column(nullable = false)
    @Builder.Default
    private Double completion = 0.0;

    @Column(nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(nullable = false)
    private String uploadUser;

    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime uploadDate = LocalDateTime.now();

    @Column
    private String updatedUser;

    @Column
    private LocalDateTime updatedDate;
}

