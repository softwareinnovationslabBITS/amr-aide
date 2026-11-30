package com.analytical.ehr.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Pair-level stats for one organism-antibiotic cell in the antibiogram matrix.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AntibioticPairStats {

    /** Total tested isolates for this organism-antibiotic pair. */
    private Integer totalTested;

    /** Resistant isolate count for this organism-antibiotic pair. */
    private Integer resistantCount;
}
