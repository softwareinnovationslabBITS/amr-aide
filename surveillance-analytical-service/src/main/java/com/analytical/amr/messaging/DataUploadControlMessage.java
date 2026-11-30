/**
 * Upload lifecycle control payload consumed from RabbitMQ.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.amr.messaging;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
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
