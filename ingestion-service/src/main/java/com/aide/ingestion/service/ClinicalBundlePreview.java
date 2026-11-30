package com.aide.ingestion.service;

import com.aide.ingestion.dto.*;
import com.aide.ingestion.reader.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

import org.apache.commons.csv.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipFile;

/** Reads complete matching companion records for a bounded set of driving observations. */
@Component
@RequiredArgsConstructor
public class ClinicalBundlePreview {
    private final ClinicalBundleBuilder builder;
    private final ObjectMapper mapper;

    @Value("${ingestion.join.max-rows-per-key:2000}")
    private int maxRowsPerKey = 2000;

    public record Comparison(
            String leftFile,
            List<String> leftKeys,
            String rightFile,
            List<String> rightKeys,
            int sampledLeftRows,
            int matchedRows,
            int multipleMatchRows,
            long rightRowsScanned,
            int matchedRightKeys,
            boolean completeRight) {}

    public Comparison compare(
            File file,
            List<ClinicalArchiveCatalog.Table> tables,
            String leftFile,
            List<String> leftKeys,
            String rightFile,
            List<String> rightKeys,
            Map<String, ?> settings)
            throws Exception {
        var left = ClinicalArchiveCatalog.table(tables, leftFile);
        ClinicalArchiveCatalog.validateColumns(left, leftKeys);
        ClinicalArchiveCatalog.validateColumns(
                ClinicalArchiveCatalog.table(tables, rightFile), rightKeys);
        if (leftKeys.size() != rightKeys.size())
            throw new IllegalArgumentException("Join key counts differ");
        Map<List<String>, Integer> counts = new HashMap<>();
        left.rows()
                .forEach(
                        row -> {
                            var key = ClinicalArchiveCatalog.key(row, leftKeys);
                            if (key != null) counts.put(key, 0);
                        });
        long[] scanned = {0};
        read(
                file,
                rightFile,
                settings,
                row -> {
                    scanned[0]++;
                    var key = ClinicalArchiveCatalog.key(row, rightKeys);
                    if (counts.containsKey(key))
                        counts.computeIfPresent(key, (ignored, count) -> Math.min(2, count + 1));
                    return true;
                });
        int matched = 0, multiple = 0;
        for (var row : left.rows()) {
            int count = counts.getOrDefault(ClinicalArchiveCatalog.key(row, leftKeys), 0);
            if (count > 0) matched++;
            if (count > 1) multiple++;
        }
        return new Comparison(
                leftFile,
                leftKeys,
                rightFile,
                rightKeys,
                left.rows().size(),
                matched,
                multiple,
                scanned[0],
                (int) counts.values().stream().filter(count -> count > 0).count(),
                true);
    }

    public static class JoinPreviewException extends IllegalArgumentException {
        private final MappingJoinDto join;

        JoinPreviewException(MappingJoinDto join, IllegalArgumentException cause) {
            super(cause.getMessage(), cause);
            this.join = join;
        }

        public MappingJoinDto getJoin() {
            return join;
        }
    }

    public List<Map<String, Object>> sample(
            File file, MappingPlanDto plan, int limit, Map<String, ?> settings) throws Exception {
        List<Map<String, String>> driving = new ArrayList<>();
        read(
                file,
                plan.getDrivingFile(),
                settings,
                row -> {
                    driving.add(row);
                    return driving.size() < limit;
                });
        List<Map<String, Object>> bundles = new ArrayList<>();
        driving.forEach(
                row -> bundles.add(builder.build(emptyPlan(plan), row, (join, parent) -> null)));
        for (MappingJoinDto join : ClinicalSourceLayout.ordered(plan)) {
            Set<List<String>> wanted = new HashSet<>();
            for (var bundle : bundles) {
                var parent = parent(bundle, join);
                var key = ClinicalArchiveCatalog.key(parent, join.getDrivingKeys());
                if (key != null) wanted.add(key);
            }
            Map<List<String>, List<Map<String, String>>> related = new HashMap<>();
            read(
                    file,
                    join.getSourceFile(),
                    settings,
                    row -> {
                        var key = ClinicalArchiveCatalog.key(row, join.getRelatedKeys());
                        if (key != null && wanted.contains(key)) {
                            var matches =
                                    related.computeIfAbsent(key, ignored -> new ArrayList<>());
                            if (matches.size() < maxRowsPerKey) {
                                matches.add(row);
                            }
                        }
                        return true;
                    });
            for (var bundle : bundles) {
                var parent = parent(bundle, join);
                var rows =
                        related.getOrDefault(
                                ClinicalArchiveCatalog.key(parent, join.getDrivingKeys()),
                                List.of());
                try {
                    bundle.put(
                            join.getRelation(),
                            ClinicalJoinRows.resolve(join, parent, rows, mapper));
                } catch (IllegalArgumentException ambiguity) {
                    throw new JoinPreviewException(join, ambiguity);
                }
            }
        }
        // Rebuild through the same assembler used by production; all source rows remain separate.
        List<Map<String, Object>> result = new ArrayList<>();
        for (int index = 0; index < driving.size(); index++) {
            var resolved = bundles.get(index);
            result.add(
                    builder.build(
                            plan,
                            driving.get(index),
                            (join, parent) -> resolved.get(join.getRelation())));
        }
        ClinicalSourceBindingValidator.validateIdentifiers(plan, result);
        return result;
    }

    private Map<String, String> parent(Map<String, Object> bundle, MappingJoinDto join) {
        Object value = bundle.get(join.getParentRelation());
        if (!(value instanceof Map<?, ?> row))
            throw new IllegalArgumentException(
                    "Clinical parent must be ONE: " + join.getParentRelation());
        Map<String, String> result = new LinkedHashMap<>();
        row.forEach(
                (key, item) -> {
                    if (item != null) result.put(key.toString(), item.toString());
                });
        return result;
    }

    private MappingPlanDto emptyPlan(MappingPlanDto plan) {
        return MappingPlanDto.builder().drivingFile(plan.getDrivingFile()).build();
    }

    @FunctionalInterface
    private interface RowConsumer {
        boolean accept(Map<String, String> row);
    }

    private void read(File file, String name, Map<String, ?> settings, RowConsumer consumer)
            throws Exception {
        try (ZipFile archive = new ZipFile(file, StandardCharsets.UTF_8)) {
            var entries = archive.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (entry.isDirectory()
                        || !Path.of(entry.getName()).getFileName().toString().equals(name))
                    continue;
                try (BufferedReader reader =
                        new BufferedReader(
                                new InputStreamReader(
                                        archive.getInputStream(entry), StandardCharsets.UTF_8))) {
                    reader.mark(65536);
                    String first = reader.readLine();
                    reader.reset();
                    try (CSVParser parser =
                            CsvParsing.format(
                                            CsvParsing.delimiter(
                                                    first == null ? "" : first, settings),
                                            settings)
                                    .parse(reader)) {
                        var headers = CsvParsing.headers(parser);
                        for (CSVRecord record : parser) {
                            Map<String, String> row = new LinkedHashMap<>();
                            for (int i = 0; i < headers.size(); i++)
                                row.put(headers.get(i), CsvParsing.value(record, i));
                            if (!consumer.accept(row)) break;
                        }
                    }
                }
                return;
            }
        }
        throw new IllegalArgumentException("Selected CSV file is missing: " + name);
    }
}
