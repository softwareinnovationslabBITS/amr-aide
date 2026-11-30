package com.analytical.amr.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Strict planner for antibiotic/gene column ranges from user parser config.
 */
public final class CsvColumnLayoutPlanner {

    private CsvColumnLayoutPlanner() {
    }

    public record Plan(
        List<int[]> antibioticPairs,
        int geneStart,
        int geneEndExclusive) {
    }

    public static Plan plan(String[] header, Map<String, Object> parserConfig) {
        List<int[]> antibioticPairs = new ArrayList<>();
        int geneStart = -1;
        int geneEndExclusive = header.length;

        Integer metadataEndColumnIndex = CsvParserConfigUtil.getInt(parserConfig,
            AmrIngestionConstants.ParserConfigKeys.METADATA_END_COLUMN_INDEX);
        Integer antibioticStartColumnIndex = CsvParserConfigUtil.getInt(parserConfig,
            AmrIngestionConstants.ParserConfigKeys.ANTIBIOTIC_START_COLUMN_INDEX);
        Integer interpretationStartColumnIndex = CsvParserConfigUtil.getInt(parserConfig,
            AmrIngestionConstants.ParserConfigKeys.INTERPRETATION_START_COLUMN_INDEX);
        String layoutMode = CsvParserConfigUtil.getString(parserConfig,
            AmrIngestionConstants.ParserConfigKeys.LAYOUT_MODE, null);
        boolean hasGeneticInformation = CsvParserConfigUtil.getBoolean(parserConfig,
            AmrIngestionConstants.ParserConfigKeys.HAS_GENETIC_INFORMATION, false);
        Integer geneticStartColumnIndex = CsvParserConfigUtil.getInt(parserConfig,
            AmrIngestionConstants.ParserConfigKeys.GENETIC_START_COLUMN_INDEX);
        if (!hasGeneticInformation) {
            geneticStartColumnIndex = null;
        }

        if (layoutMode == null || layoutMode.isBlank()) {
            throw new IllegalArgumentException("Missing parser config: layoutMode");
        }
        if (!AmrIngestionConstants.LayoutMode.PAIRWISE_ADJACENT.equalsIgnoreCase(layoutMode)
            && !AmrIngestionConstants.LayoutMode.GROUPED_BLOCKS.equalsIgnoreCase(layoutMode)) {
            throw new IllegalArgumentException("Invalid layoutMode: " + layoutMode);
        }
        if (hasGeneticInformation && geneticStartColumnIndex == null) {
            throw new IllegalArgumentException(
                    "Missing parser config: geneticStartColumnIndex when hasGeneticInformation=true");
        }

        if (antibioticStartColumnIndex == null) {
            throw new IllegalArgumentException("Missing parser config: antibioticStartColumnIndex");
        }

        int antibioticStart = requireIndexInRange(
                "antibioticStartColumnIndex",
                antibioticStartColumnIndex,
                header.length);

        if (metadataEndColumnIndex != null && metadataEndColumnIndex >= antibioticStart) {
            throw new IllegalArgumentException(
                    "Invalid parser config: metadataEndColumnIndex must be before antibioticStartColumnIndex");
        }

        Integer configuredGeneStart = null;
        if (hasGeneticInformation && geneticStartColumnIndex != null) {
            configuredGeneStart = requireIndexInRange(
                    "geneticStartColumnIndex",
                    geneticStartColumnIndex,
                    header.length);
            if (configuredGeneStart <= antibioticStart) {
                throw new IllegalArgumentException(
                        "geneticStartColumnIndex must be greater than antibioticStartColumnIndex");
            }
            geneStart = configuredGeneStart;
        }

        int antibioticRegionEndExclusive = configuredGeneStart != null ? configuredGeneStart : header.length;

        if (antibioticStart >= antibioticRegionEndExclusive) {
            throw new IllegalArgumentException(
                    "Invalid parser config: antibioticStartColumnIndex must be before the genetic marker region");
        }

        if (AmrIngestionConstants.LayoutMode.PAIRWISE_ADJACENT.equalsIgnoreCase(layoutMode)) {
            int interpretationStart = antibioticStart + 1;
            if (interpretationStartColumnIndex != null && interpretationStartColumnIndex != interpretationStart) {
                throw new IllegalArgumentException(
                        "interpretationStartColumnIndex must equal antibioticStartColumnIndex + 1 for pairwise layout");
            }

            if (interpretationStart >= antibioticRegionEndExclusive) {
                throw new IllegalArgumentException(
                        "Invalid parser config: pairwise layout requires antibiotic/interpretation column pairs");
            }

            for (int antibioticIdx = antibioticStart; antibioticIdx + 1 < antibioticRegionEndExclusive; antibioticIdx += 2) {
                int interpretationIdx = antibioticIdx + 1;
                if (interpretationIdx < antibioticRegionEndExclusive) {
                    antibioticPairs.add(new int[] { antibioticIdx, interpretationIdx });
                }
            }
        } else {
            int interpretationStart;
            if (interpretationStartColumnIndex != null) {
                interpretationStart = requireIndexInRange(
                        "interpretationStartColumnIndex",
                        interpretationStartColumnIndex,
                        header.length);
            } else {
                int groupedColumns = antibioticRegionEndExclusive - antibioticStart;
                if (groupedColumns < 2) {
                    throw new IllegalArgumentException(
                            "Invalid parser config: grouped layout requires antibiotic and interpretation columns");
                }
                if (groupedColumns % 2 != 0) {
                    throw new IllegalArgumentException(
                            "Invalid parser config: grouped layout antibiotic region must contain an even number of columns");
                }
                interpretationStart = antibioticStart + (groupedColumns / 2);
            }

            if (interpretationStart <= antibioticStart || interpretationStart >= antibioticRegionEndExclusive) {
                throw new IllegalArgumentException(
                        "Invalid parser config: interpretationStartColumnIndex is outside grouped layout antibiotic region");
            }

            int antibioticCount = interpretationStart - antibioticStart;
            int interpretationCount = antibioticRegionEndExclusive - interpretationStart;
            if (antibioticCount != interpretationCount) {
                throw new IllegalArgumentException(
                        "Invalid parser config: grouped layout must have equal antibiotic and interpretation columns");
            }

            for (int offset = 0; offset < antibioticCount; offset++) {
                int antibioticIdx = antibioticStart + offset;
                int interpretationIdx = interpretationStart + offset;
                antibioticPairs.add(new int[] { antibioticIdx, interpretationIdx });
            }
        }

        if (!hasGeneticInformation) {
            geneStart = -1;
        }

        return new Plan(antibioticPairs, geneStart, geneEndExclusive);
    }

    private static int requireIndexInRange(String fieldName, Integer configuredIndex, int headerLength) {
        if (configuredIndex == null) {
            throw new IllegalArgumentException("Missing parser config: " + fieldName);
        }
        if (configuredIndex < 0 || configuredIndex >= headerLength) {
            throw new IllegalArgumentException(
                    "Invalid parser config: " + fieldName + "=" + configuredIndex + " out of range (0.."
                            + (headerLength - 1) + ")");
        }
        return configuredIndex;
    }

}
