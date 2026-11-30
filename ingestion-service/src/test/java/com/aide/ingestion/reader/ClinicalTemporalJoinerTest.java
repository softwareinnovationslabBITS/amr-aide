package com.aide.ingestion.reader;

import com.aide.ingestion.dto.MappingJoinDto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClinicalTemporalJoinerTest {
    @Test
    void selectsNearestRecordInsideTheExplicitWindow() {
        var policy = policy(MappingJoinDto.Temporal.Direction.NEAREST, MappingJoinDto.Temporal.TiePolicy.ERROR, 3600);
        Map<String, String> matched = ClinicalTemporalJoiner.resolve("prior_abx",
                Map.of("culture_time", "2026-05-10T10:00:00Z"),
                List.of(Map.of("dose_time", "2026-05-10T08:00:00Z", "drug", "old"),
                        Map.of("dose_time", "2026-05-10T09:30:00Z", "drug", "near")), policy);

        assertEquals("near", matched.get("drug"));
    }

    @Test
    void requiresReviewWhenNearestCandidatesTieAndReturnsNoMatchOutsideWindow() {
        var errorOnTie = policy(MappingJoinDto.Temporal.Direction.NEAREST, MappingJoinDto.Temporal.TiePolicy.ERROR, 3600);
        Map<String, String> driver = Map.of("culture_time", "2026-05-10T10:00:00Z");
        List<Map<String, String>> tied = List.of(
                Map.of("dose_time", "2026-05-10T09:00:00Z", "drug", "before"),
                Map.of("dose_time", "2026-05-10T11:00:00Z", "drug", "after"));
        assertThrows(ClinicalTemporalJoiner.AmbiguousTemporalJoinException.class,
                () -> ClinicalTemporalJoiner.resolve("prior_abx", driver, tied, errorOnTie));

        assertNull(ClinicalTemporalJoiner.resolve("prior_abx", driver,
                List.of(Map.of("dose_time", "2026-05-10T12:00:01Z")), errorOnTie));
    }

    @Test
    void honorsDirectionAndDeterministicTiePolicy() {
        var beforeLatest = policy(MappingJoinDto.Temporal.Direction.BEFORE, MappingJoinDto.Temporal.TiePolicy.LATEST, 7200);
        Map<String, String> matched = ClinicalTemporalJoiner.resolve("prior_abx",
                Map.of("culture_time", "2026-05-10T10:00:00Z"),
                List.of(Map.of("dose_time", "2026-05-10T09:00:00Z", "drug", "latest"),
                        Map.of("dose_time", "2026-05-10T09:00:00Z", "drug", "other"),
                        Map.of("dose_time", "2026-05-10T11:00:00Z", "drug", "after")), beforeLatest);

        assertEquals("other", matched.get("drug"));
    }

    private MappingJoinDto.Temporal policy(MappingJoinDto.Temporal.Direction direction,
                                           MappingJoinDto.Temporal.TiePolicy tiePolicy, long windowSeconds) {
        return MappingJoinDto.Temporal.builder().drivingTimeField("culture_time").relatedTimeField("dose_time")
                .windowSeconds(windowSeconds).direction(direction).tiePolicy(tiePolicy).build();
    }
}
