/**
 * Message payload received from the data upload queue.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.ehr.messaging;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DataUploadMessage {
    private String jobId;
    private String filePath;
    private String fileName;
    private String fileType;
    private Map<String, String> columnMapping;
    private Map<String, Object> parserConfig;
    private String uploadUser;
    private String uploadDate;
    private String traceId;
}
