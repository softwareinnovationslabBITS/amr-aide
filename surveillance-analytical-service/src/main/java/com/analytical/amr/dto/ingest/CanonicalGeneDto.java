package com.analytical.amr.dto.ingest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Resistance gene result within a canonical surveillance record.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CanonicalGeneDto {
    private String geneName;
    private Boolean present;
}
