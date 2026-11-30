package com.analytical.ehr.dto.ingest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Summary of clinical batch ingestion persistence outcome.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchIngestResult {
    private int inserted;
    private int duplicates;
    private int rejected;
    private int conflicted;
    private String status;
    private String message;

    public static BatchIngestResult success(int inserted, int duplicates, int rejected) {
        return success(inserted, duplicates, rejected, 0);
    }

    public static BatchIngestResult success(int inserted, int duplicates, int rejected, int conflicted) {
        return BatchIngestResult.builder()
                .inserted(inserted)
                .duplicates(duplicates)
                .rejected(rejected)
                .conflicted(conflicted)
                .status("SUCCESS")
                .message(String.format("Processed records (inserted: %d, duplicates: %d, rejected: %d, conflicted: %d)",
                        inserted, duplicates, rejected, conflicted))
                .build();
    }

    public static BatchIngestResult error(String message) {
        return BatchIngestResult.builder()
                .status("ERROR")
                .message(message)
                .build();
    }
}
