package com.aide.ingestion.reader;

import com.aide.ingestion.dto.MappingJoinDto;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Shared deterministic temporal selection for preview and production join candidates. */
public final class ClinicalTemporalJoiner {
    private ClinicalTemporalJoiner() {}

    public static Map<String, String> resolve(
            String relation,
            Map<String, String> drivingRow,
            List<Map<String, String>> candidates,
            MappingJoinDto.Temporal policy) {
        Instant drivingTime =
                parse(
                        drivingRow.get(policy.getDrivingTimeField()),
                        relation,
                        policy.getDrivingTimeField());
        if (drivingTime == null) return null;
        Duration window = Duration.ofSeconds(policy.getWindowSeconds());
        List<TimedRow> eligible = new ArrayList<>();
        for (int index = 0; index < candidates.size(); index++) {
            Map<String, String> candidate = candidates.get(index);
            Instant relatedTime =
                    parse(
                            candidate.get(policy.getRelatedTimeField()),
                            relation,
                            policy.getRelatedTimeField());
            if (relatedTime == null
                    || Duration.between(drivingTime, relatedTime).abs().compareTo(window) > 0)
                continue;
            if (policy.getDirection() == MappingJoinDto.Temporal.Direction.BEFORE
                    && relatedTime.isAfter(drivingTime)) continue;
            if (policy.getDirection() == MappingJoinDto.Temporal.Direction.AFTER
                    && relatedTime.isBefore(drivingTime)) continue;
            eligible.add(new TimedRow(relatedTime, index, candidate));
        }
        if (eligible.isEmpty()) return null;
        Comparator<TimedRow> ranking =
                switch (policy.getDirection()) {
                    case BEFORE -> Comparator.comparing(TimedRow::time).reversed();
                    case AFTER -> Comparator.comparing(TimedRow::time);
                    case NEAREST -> Comparator.comparing(
                            row -> Duration.between(drivingTime, row.time()).abs());
                };
        eligible.sort(ranking.thenComparingInt(TimedRow::sourceOrdinal));
        TimedRow best = eligible.get(0);
        List<TimedRow> tied =
                eligible.stream()
                        .filter(row -> sameRank(best, row, drivingTime, policy.getDirection()))
                        .toList();
        if (tied.size() > 1) {
            if (policy.getTiePolicy() == MappingJoinDto.Temporal.TiePolicy.ERROR) {
                throw new AmbiguousTemporalJoinException(
                        "Temporal join "
                                + relation
                                + " has "
                                + tied.size()
                                + " equally ranked related rows; choose EARLIEST or LATEST tie"
                                + " handling");
            }
            if (policy.getTiePolicy() == MappingJoinDto.Temporal.TiePolicy.EARLIEST) {
                return tied.stream()
                        .min(
                                Comparator.comparing(TimedRow::time)
                                        .thenComparingInt(TimedRow::sourceOrdinal))
                        .orElseThrow()
                        .row();
            }
            return tied.stream()
                    .max(
                            Comparator.comparing(TimedRow::time)
                                    .thenComparingInt(TimedRow::sourceOrdinal))
                    .orElseThrow()
                    .row();
        }
        return best.row();
    }

    private static boolean sameRank(
            TimedRow left,
            TimedRow right,
            Instant driving,
            MappingJoinDto.Temporal.Direction direction) {
        return switch (direction) {
            case BEFORE, AFTER -> left.time().equals(right.time());
            case NEAREST -> Duration.between(driving, left.time())
                    .abs()
                    .equals(Duration.between(driving, right.time()).abs());
        };
    }

    private static Instant parse(String value, String relation, String field) {
        if (value == null || value.isBlank()) return null;
        try {
            return Instant.parse(value.trim());
        } catch (Exception ignored) {
        }
        try {
            return OffsetDateTime.parse(value.trim()).toInstant();
        } catch (Exception ignored) {
        }
        try {
            return LocalDateTime.parse(value.trim()).toInstant(ZoneOffset.UTC);
        } catch (Exception ignored) {
        }
        try {
            return LocalDate.parse(value.trim()).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (Exception ignored) {
        }
        throw new IllegalArgumentException(
                "Temporal join "
                        + relation
                        + " cannot parse field "
                        + field
                        + "; use an ISO date or date-time");
    }

    private record TimedRow(Instant time, int sourceOrdinal, Map<String, String> row) {}

    public static final class AmbiguousTemporalJoinException extends IllegalArgumentException {
        public AmbiguousTemporalJoinException(String message) {
            super(message);
        }
    }
}
