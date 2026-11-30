package com.analytical.amr.dto.ingest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Summary of batch ingestion persistence outcome.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchIngestResult {
    private int inserted;
    private int duplicates;
    private int rejected;
    private String status;
    private String message;

    public static BatchIngestResult success(int inserted, int duplicates, int rejected) {
        return BatchIngestResult.builder()
                .inserted(inserted)
                .duplicates(duplicates)
                .rejected(rejected)
                .status("SUCCESS")
                .message(String.format("Successfully processed %d records (inserted: %d, duplicates: %d, rejected: %d)",
                        inserted + duplicates + rejected, inserted, duplicates, rejected))
                .build();
    }

    public static BatchIngestResult error(String message) {
        return BatchIngestResult.builder()
                .status("ERROR")
                .message(message)
                .build();
    }
}

