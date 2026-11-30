package com.aide.ingestion.service;

import com.aide.ingestion.dto.ColumnProfileDto;
import com.aide.ingestion.dto.FileProfileDto;
import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.reader.CsvParsing;
import com.aide.ingestion.reader.PreviewRowSampler;
import com.aide.ingestion.reader.ZipArchiveSampler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Fast, streaming single-pass dataset profiler. Computes min, max, distinct categorical values,
 * null percentages, and inferred types across the entire staged file in O(1) memory.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FileProfilerService {

    private final ZipArchiveSampler zipSampler;
    private final ClinicalArchivePlanner clinicalArchivePlanner;
    private final com.aide.ingestion.reader.ClinicalArchiveCatalog clinicalArchiveCatalog;
    private final com.aide.ingestion.reader.XlsxTableReader xlsxTableReader;

    private static final int MAX_DISTINCT_TRACKED = 50;
    private static final int PREVIEW_SAMPLE_ROWS = 20;

    public FileProfileDto profileFile(File file) throws Exception {
        return profileFile(file, Collections.emptyMap());
    }

    public FileProfileDto profileFile(File file, Map<String, ?> parserSettings) throws Exception {
        return profileFile(file, parserSettings, null);
    }

    public FileProfileDto profileFile(
            File file, Map<String, ?> parserSettings, MappingPlanDto mappingPlan) throws Exception {
        String name = file.getName().toLowerCase(Locale.ROOT);
        long fileSize = file.length();

        if (name.endsWith(".zip")) {
            return profileZipFile(file, fileSize, parserSettings, mappingPlan);
        } else if (name.endsWith(".xlsx")) {
            return profileXlsxFile(file, fileSize);
        } else {
            return profileCsvFile(file, fileSize, parserSettings);
        }
    }

    private FileProfileDto profileXlsxFile(File file, long fileSize) throws Exception {
        long[] totalRows = new long[1];
        List<String> headers = xlsxTableReader.readHeaders(file);
        Map<String, ColumnStatsTracker> trackers = new LinkedHashMap<>();
        for (String header : headers) trackers.put(header, new ColumnStatsTracker(header));

        PreviewRowSampler<Map<String, Object>> sampler =
                new PreviewRowSampler<>(PREVIEW_SAMPLE_ROWS);

        xlsxTableReader.streamRows(
                file,
                0,
                row -> {
                    totalRows[0]++;
                    int slot = sampler.nextSlot();
                    Map<String, Object> sampleRow = slot >= 0 ? new LinkedHashMap<>() : null;

                    for (String h : headers) {
                        Object raw = row.get(h);
                        String val = raw != null ? raw.toString().trim() : null;
                        if (val != null
                                && (val.isEmpty()
                                        || "-".equals(val)
                                        || "NULL".equalsIgnoreCase(val)
                                        || "NA".equalsIgnoreCase(val))) {
                            val = null;
                        }

                        ColumnStatsTracker tracker = trackers.get(h);
                        if (tracker != null) {
                            tracker.observe(val);
                        }

                        if (sampleRow != null) {
                            sampleRow.put(h, val);
                        }
                    }

                    if (sampleRow != null) {
                        sampler.put(slot, sampleRow);
                    }
                });

        List<Map<String, Object>> sampleRows = sampler.rows();
        List<ColumnProfileDto> columnProfiles = new ArrayList<>(trackers.size());
        for (ColumnStatsTracker tracker : trackers.values()) {
            columnProfiles.add(tracker.toDto(totalRows[0]));
        }

        log.info(
                "Profiled XLSX input file={} sizeBytes={} rows={} columns={}",
                file.getName(),
                fileSize,
                totalRows[0],
                headers.size());

        return FileProfileDto.builder()
                .fileName(file.getName())
                .fileSizeBytes(fileSize)
                .totalRows(totalRows[0])
                .columnCount(headers.size())
                .previewRowsCount(sampleRows.size())
                .columns(columnProfiles)
                .sampleRows(sampleRows)
                .isMultiFileZip(false)
                .parserSettings(
                        Map.of(
                                "format",
                                "xlsx",
                                "headerRow",
                                1,
                                "trim",
                                true,
                                "skipEmptyLines",
                                true))
                .build();
    }

    private FileProfileDto profileCsvFile(File file, long fileSize, Map<String, ?> parserSettings)
            throws Exception {
        char delimiter = CsvParsing.delimiter(file, parserSettings);
        CSVFormat format = CsvParsing.format(file, parserSettings);

        long totalRows = 0;
        List<String> headers = new ArrayList<>();
        Map<String, ColumnStatsTracker> trackers = new LinkedHashMap<>();
        PreviewRowSampler<Map<String, Object>> sampler =
                new PreviewRowSampler<>(PREVIEW_SAMPLE_ROWS);

        try (Reader reader =
                        new BufferedReader(new FileReader(file, StandardCharsets.UTF_8), 32768);
                CSVParser parser = format.parse(reader)) {

            headers.addAll(CsvParsing.headers(parser));
            for (String header : headers) trackers.put(header, new ColumnStatsTracker(header));

            for (CSVRecord record : parser) {
                totalRows++;

                int slot = sampler.nextSlot();
                Map<String, Object> rowMap = slot >= 0 ? new LinkedHashMap<>() : null;

                for (int column = 0; column < headers.size(); column++) {
                    String h = headers.get(column);
                    String val = CsvParsing.value(record, column);
                    if (val != null) {
                        val = val.trim();
                        if (val.isEmpty()
                                || "-".equals(val)
                                || "NULL".equalsIgnoreCase(val)
                                || "NA".equalsIgnoreCase(val)) {
                            val = null;
                        }
                    }

                    ColumnStatsTracker tracker = trackers.get(h);
                    if (tracker != null) {
                        tracker.observe(val);
                    }

                    if (rowMap != null) {
                        rowMap.put(h, val);
                    }
                }

                if (rowMap != null) {
                    sampler.put(slot, rowMap);
                }
            }
        }

        List<Map<String, Object>> sampleRows = sampler.rows();
        List<ColumnProfileDto> columnProfiles = new ArrayList<>(trackers.size());
        for (ColumnStatsTracker tracker : trackers.values()) {
            columnProfiles.add(tracker.toDto(totalRows));
        }

        log.info(
                "Profiled CSV input file={} sizeBytes={} rows={} columns={}",
                file.getName(),
                fileSize,
                totalRows,
                headers.size());

        return FileProfileDto.builder()
                .fileName(file.getName())
                .fileSizeBytes(fileSize)
                .totalRows(totalRows)
                .columnCount(headers.size())
                .previewRowsCount(sampleRows.size())
                .columns(columnProfiles)
                .sampleRows(sampleRows)
                .isMultiFileZip(false)
                .parserSettings(
                        Map.of(
                                "delimiter",
                                delimiter == '\t' ? "\\t" : Character.toString(delimiter),
                                "headerRow",
                                1,
                                "trim",
                                true,
                                "skipEmptyLines",
                                true))
                .build();
    }

    private FileProfileDto profileZipFile(
            File file, long fileSize, Map<String, ?> parserSettings, MappingPlanDto mappingPlan)
            throws Exception {
        MappingPlanDto sourcePlan =
                mappingPlan != null && mappingPlan.getDrivingFile() != null
                        ? mappingPlan
                        : clinicalArchivePlanner.plan(file, parserSettings, mappingPlan, null);
        ZipArchiveSampler.ZipSampleResult zipResult =
                zipSampler.inspectAndSample(file, 50, sourcePlan, parserSettings);

        List<ColumnProfileDto> columnProfiles = new ArrayList<>();
        var tables = clinicalArchiveCatalog.inspect(file, parserSettings);
        for (var source : ClinicalSourceLayout.sources(sourcePlan).entrySet()) {
            var table =
                    com.aide.ingestion.reader.ClinicalArchiveCatalog.table(
                            tables, source.getValue());
            for (var column : table.columns()) {
                columnProfiles.add(
                        ColumnProfileDto.builder()
                                .name(source.getKey() + "." + column.name())
                                .inferredType(column.type())
                                .totalRows(table.sampledRows())
                                .nullCount(table.sampledRows() - column.present())
                                .nullPercentage(
                                        table.sampledRows() == 0
                                                ? 0
                                                : 100.0
                                                        * (table.sampledRows() - column.present())
                                                        / table.sampledRows())
                                .distinctCount(column.sampleDistinct())
                                .sampleDistinctValues(List.of())
                                .build());
            }
        }
        long bundleSize = zipResult.sampleBundles.size();

        log.info(
                "Profiled ZIP input file={} sizeBytes={} previewBundles={} members={}",
                file.getName(),
                fileSize,
                bundleSize,
                zipResult.fileNames.size());

        return FileProfileDto.builder()
                .sourcePlan(sourcePlan)
                .sampled(true)
                .fileName(file.getName() + " (" + zipResult.detectedPreset + " Bundle)")
                .fileSizeBytes(fileSize)
                .totalRows(0)
                .columnCount(columnProfiles.size())
                .previewRowsCount((int) bundleSize)
                .columns(columnProfiles)
                .sampleRows(zipResult.sampleBundles)
                .fileList(zipResult.fileNames)
                .headersByFile(
                        zipResult.headersByFile != null
                                ? zipResult.headersByFile
                                : Collections.emptyMap())
                .isMultiFileZip(true)
                .build();
    }

    private static class ColumnStatsTracker {
        private final String name;
        private long nullCount = 0;
        private long nonNullCount = 0;
        private final Set<String> distinctValues = new LinkedHashSet<>();
        private boolean isInteger = true;
        private boolean isDecimal = true;
        private Double minNumeric = null;
        private Double maxNumeric = null;

        public ColumnStatsTracker(String name) {
            this.name = name;
        }

        public void observe(String val) {
            if (val == null) {
                nullCount++;
                return;
            }

            nonNullCount++;

            if (distinctValues.size() < MAX_DISTINCT_TRACKED) {
                distinctValues.add(val);
            }

            if (isInteger || isDecimal) {
                try {
                    double d = Double.parseDouble(val);
                    if (minNumeric == null || d < minNumeric) minNumeric = d;
                    if (maxNumeric == null || d > maxNumeric) maxNumeric = d;

                    if (isInteger && (d % 1 != 0 || val.contains("."))) {
                        isInteger = false;
                    }
                } catch (NumberFormatException nfe) {
                    isInteger = false;
                    isDecimal = false;
                }
            }
        }

        public ColumnProfileDto toDto(long totalRows) {
            String inferredType;
            if (nonNullCount == 0) {
                inferredType = "UNKNOWN";
            } else if (isInteger) {
                inferredType = "INTEGER";
            } else if (isDecimal) {
                inferredType = "DECIMAL";
            } else if (distinctValues.size() == 2
                    && distinctValues.stream()
                            .allMatch(
                                    v ->
                                            "true".equalsIgnoreCase(v)
                                                    || "false".equalsIgnoreCase(v)
                                                    || "1".equals(v)
                                                    || "0".equals(v))) {
                inferredType = "BOOLEAN";
            } else {
                inferredType = "STRING";
            }

            double nullPct = totalRows > 0 ? (double) nullCount / totalRows * 100.0 : 0.0;
            String minStr =
                    minNumeric != null
                            ? (isInteger
                                    ? String.valueOf(minNumeric.longValue())
                                    : String.valueOf(minNumeric))
                            : null;
            String maxStr =
                    maxNumeric != null
                            ? (isInteger
                                    ? String.valueOf(maxNumeric.longValue())
                                    : String.valueOf(maxNumeric))
                            : null;

            return ColumnProfileDto.builder()
                    .name(name)
                    .inferredType(inferredType)
                    .totalRows(totalRows)
                    .nullCount(nullCount)
                    .nullPercentage(Math.round(nullPct * 10.0) / 10.0)
                    .min(minStr)
                    .max(maxStr)
                    .distinctCount(distinctValues.size())
                    .sampleDistinctValues(new ArrayList<>(distinctValues))
                    .build();
        }
    }
}
