package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** Explicit clinical relationship used when header-derived key inference is not sufficient. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MappingJoinDto {
    private String relation;
    private String sourceFile;
    @Builder.Default private String parentRelation = "cohort";
    @Builder.Default private List<String> drivingKeys = new ArrayList<>();
    @Builder.Default private List<String> relatedKeys = new ArrayList<>();
    private Cardinality cardinality;
    private Temporal temporal;

    public enum Cardinality {
        ONE,
        MANY
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Temporal {
        private String drivingTimeField;
        private String relatedTimeField;
        private Long windowSeconds;
        private Direction direction;
        private TiePolicy tiePolicy;

        public enum Direction {
            BEFORE,
            AFTER,
            NEAREST
        }

        public enum TiePolicy {
            ERROR,
            EARLIEST,
            LATEST
        }
    }
}
