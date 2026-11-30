/**
 * Message payload published to report WGS job progress.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.analytical.wgs.messaging;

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
    private Integer failedRows;
    private Integer totalRows;
    private Double completion;
    private String traceId;
}
