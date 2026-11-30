package com.analytical.ehr.service;

import com.analytical.ehr.entity.FactAmr;
import com.analytical.ehr.entity.SusceptibilityType;
import java.time.OffsetDateTime;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ClinicalReadingResolver {
    private ClinicalReadingResolver() { }

    public static boolean mergeDuplicate(FactAmr existing, FactAmr incoming) {
        SusceptibilityType oldReading = existing.getSusceptibility();
        SusceptibilityType newReading = incoming.getSusceptibility();
        boolean same = oldReading == newReading;
        boolean incomingPreferred = isPreferred(incoming, existing);
        if (oldReading == null && newReading != null && !Boolean.TRUE.equals(existing.getResultConflict())) {
            existing.setSusceptibility(newReading);
            copyResultMetadata(existing, incoming);
            return true;
        }
        if (newReading == null) return true;
        if (same) {
            if (incomingPreferred) copyResultMetadata(existing, incoming);
            return true;
        }
        if (incomingPreferred) {
            existing.setSusceptibility(newReading);
            existing.setResultConflict(false);
            copyResultMetadata(existing, incoming);
            return true;
        }
        if (isPreferred(existing, incoming)) return true;
        existing.setSusceptibility(null);
        existing.setResultConflict(true);
        log.warn("Conflicting clinical AST in batch job={} organism={} antibiotic={}",
                existing.getJobId(), existing.getOrganism() == null ? null : existing.getOrganism().getOrganismName(),
                existing.getAntibiotic() == null ? null : existing.getAntibiotic().getAntibioticName());
        return false;
    }

    private static boolean isPreferred(FactAmr candidate, FactAmr other) {
        if (Boolean.TRUE.equals(other.getResultIsPreliminary()) && Boolean.FALSE.equals(candidate.getResultIsPreliminary())) return true;
        if (Boolean.TRUE.equals(candidate.getResultIsPreliminary()) && Boolean.FALSE.equals(other.getResultIsPreliminary())) return false;
        OffsetDateTime candidateTime = candidate.getResultObservedAt();
        OffsetDateTime otherTime = other.getResultObservedAt();
        return candidateTime != null && (otherTime == null || candidateTime.isAfter(otherTime));
    }

    private static void copyResultMetadata(FactAmr target, FactAmr source) {
        target.setResultObservedAt(source.getResultObservedAt());
        target.setResultIsPreliminary(source.getResultIsPreliminary());
    }

}
