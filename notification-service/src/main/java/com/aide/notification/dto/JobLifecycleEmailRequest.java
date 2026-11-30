package com.aide.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobLifecycleEmailRequest {
    private String toEmail;
    private String jobId;
    private String fileName;
    private String domain;
    private String eventType; // STARTED, COMPLETED, FAILED
    private Integer totalRows;
    private Integer persistedRows;
    private Integer failedRows;
    private Long durationSeconds;
    private Map<String, Object> extraDetails;
}

