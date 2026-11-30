package com.analytical.ehr.messaging;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Message payload for pause/resume/cancel/delete control commands.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataUploadControlMessage {
    private String jobId;
    private String fileType;
    private String action;
    private String requestedBy;
    private String messageId;
    private Long actionEpochMs;
    private String traceId;
}
