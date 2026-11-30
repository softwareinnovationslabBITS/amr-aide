package com.aide.ingestion.reader;

import com.fasterxml.jackson.annotation.JsonIgnore;

import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipFile;

/** Bounded source evidence collected before clinical roles or joins are selected. */
@Component
public class ClinicalArchiveCatalog {
    @Value("${ingestion.clinical.profile-rows:500}")
    private int profileRows = 500;

    @Value("${ingestion.clinical.candidate-pairs-per-table:8}")
    private int candidatePairs = 8;

    private static final java.util.regex.Pattern AMR_RELEVANT_COLUMN_PATTERN =
            java.util.regex.Pattern.compile(
                    "(?i).*(organism|species|pathogen|bug|isolate|antibiotic|medication|drug|antimicrobial"
                            + "|susceptibility|pheno|ast|interpretation|sir|ris|mic|dilution|zone"
                            + "|culture|specimen|cohort|accession|age|gender|sex|birth|dob"
                            + "|ward|department|unit|clinic|care_setting|hosp_ward|icu|inpatient|outpatient"
                            + "|days.*culture|time.*culture|last.*dose).*");

    public static boolean isAmrCandidate(Table table) {
        if (table == null || table.columns() == null) return false;
        return table.columns().stream()
                .anyMatch(c -> c.name() != null && AMR_RELEVANT_COLUMN_PATTERN.matcher(c.name()).matches());
    }

    public List<Table> filterAmrRelevantTables(List<Table> tables, String instruction) {
        if (tables == null || tables.size() <= 4) return tables;
        List<Table> filtered = new ArrayList<>();
        for (Table table : tables) {
            boolean mentioned = instruction != null
                    && instruction.toLowerCase(Locale.ROOT).contains(table.file().toLowerCase(Locale.ROOT));
            if (mentioned || isAmrCandidate(table)) {
                filtered.add(table);
            }
        }
        return filtered.isEmpty() ? tables : filtered;
    }

    public record Column(String name, String type, int present, int sampleDistinct) {}

    public record Table(
            String file,
            int sampledRows,
            boolean complete,
            List<Column> columns,
            @JsonIgnore List<Map<String, String>> rows) {}

    public record Comparison(
            String leftFile,
            List<String> leftKeys,
            String rightFile,
            List<String> rightKeys,
            int sampledLeftRows,
            int matchedRows,
            int multipleMatchRows,
            int rightDistinctKeys) {}

    public record KeyEvidence(
            List<String> leftKeys,
            List<String> rightKeys,
            int matchedRows,
            int multipleMatchRows,
            int rightDistinctKeys) {}

    public record TablePair(
            String leftFile, String rightFile, int sampledLeftRows, List<KeyEvidence> candidates) {}

    public List<TablePair> comparisonEvidence(List<Table> tables) {
        Map<List<String>, List<Comparison>> pairs = new LinkedHashMap<>();
        for (Comparison comparison : candidates(tables)) {
            pairs.computeIfAbsent(
                            List.of(comparison.leftFile(), comparison.rightFile()),
                            ignored -> new ArrayList<>())
                    .add(comparison);
        }
        List<TablePair> result = new ArrayList<>();
        pairs.forEach(
                (files, comparisons) -> {
                    comparisons.sort(
                            Comparator.comparingInt(
                                            (Comparison comparison) -> comparison.leftKeys().size())
                                    .reversed());
                    var evidence =
                            comparisons.stream()
                                    .map(
                                            comparison ->
                                                    new KeyEvidence(
                                                            comparison.leftKeys(),
                                                            comparison.rightKeys(),
                                                            comparison.matchedRows(),
                                                            comparison.multipleMatchRows(),
                                                            comparison.rightDistinctKeys()))
                                    .toList();
                    result.add(
                            new TablePair(
                                    files.get(0),
                                    files.get(1),
                                    comparisons.get(0).sampledLeftRows(),
                                    evidence));
                });
        return result;
    }

    public List<Table> inspect(File source, Map<String, ?> settings) throws Exception {
        if (profileRows < 1)
            throw new IllegalStateException("Clinical profile rows must be positive");
        List<Table> tables = new ArrayList<>();
        Set<String> names = new HashSet<>();
        try (ZipFile archive = new ZipFile(source, StandardCharsets.UTF_8)) {
            var entries = archive.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = Path.of(entry.getName()).getFileName().toString();
                if (name.toLowerCase(Locale.ROOT).endsWith(".zip"))
                    throw new IllegalArgumentException("Nested ZIP archives are not supported");
                if (!name.toLowerCase(Locale.ROOT).endsWith(".csv")) continue;
                if (!names.add(name.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException(
                            "Clinical CSV filenames must be unique: " + name);
                List<Map<String, String>> rows = new ArrayList<>();
                List<String> headers;
                boolean complete;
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
                        headers = CsvParsing.headers(parser);
                        if (headers.isEmpty() || new HashSet<>(headers).size() != headers.size())
                            throw new IllegalArgumentException(
                                    "CSV headers must be present and unique: " + name);
                        var records = parser.iterator();
                        while (rows.size() < profileRows && records.hasNext()) {
                            CSVRecord record = records.next();
                            Map<String, String> row = new LinkedHashMap<>();
                            for (int index = 0; index < headers.size(); index++)
                                row.put(headers.get(index), CsvParsing.value(record, index));
                            rows.add(row);
                        }
                        complete = !records.hasNext();
                    }
                }
                List<Column> columns = new ArrayList<>();
                for (String header : headers) {
                    List<String> values =
                            rows.stream()
                                    .map(row -> row.get(header))
                                    .filter(Objects::nonNull)
                                    .filter(v -> !v.isBlank())
                                    .toList();
                    String type =
                            values.isEmpty()
                                    ? "unknown"
                                    : values.stream()
                                                    .allMatch(v -> v.matches("[-+]?\\d+(\\.\\d+)?"))
                                            ? "numeric-looking text"
                                            : "text";
                    columns.add(
                            new Column(header, type, values.size(), new HashSet<>(values).size()));
                }
                tables.add(new Table(name, rows.size(), complete, columns, rows));
            }
        }
        if (tables.isEmpty())
            throw new IllegalArgumentException("Clinical ZIP contains no CSV tables");
        return tables;
    }

    public Comparison compare(
            List<Table> tables,
            String leftFile,
            List<String> leftKeys,
            String rightFile,
            List<String> rightKeys) {
        Table left = table(tables, leftFile), right = table(tables, rightFile);
        validateColumns(left, leftKeys);
        validateColumns(right, rightKeys);
        if (leftKeys.size() != rightKeys.size())
            throw new IllegalArgumentException("Join key lists must have equal lengths");
        Map<List<String>, Integer> counts = new HashMap<>();
        for (var row : right.rows()) {
            var key = key(row, rightKeys);
            if (key != null) counts.merge(key, 1, Integer::sum);
        }
        int matched = 0, multiple = 0;
        for (var row : left.rows()) {
            int count = counts.getOrDefault(key(row, leftKeys), 0);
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
                counts.size());
    }

    public List<Comparison> candidates(List<Table> tables) {
        List<Comparison> result = new ArrayList<>();
        for (Table left : tables)
            for (Table right : tables) {
                if (left == right) continue;
                List<Comparison> pair = new ArrayList<>();
                for (Column a : left.columns())
                    for (Column b : right.columns()) {
                        if (!candidate(a, left.sampledRows()) || !candidate(b, right.sampledRows()))
                            continue;
                        var comparison =
                                compare(
                                        tables,
                                        left.file(),
                                        List.of(a.name()),
                                        right.file(),
                                        List.of(b.name()));
                        if (comparison.matchedRows() > 0) pair.add(comparison);
                    }
                pair.sort(
                        Comparator.comparingInt(Comparison::matchedRows)
                                .reversed()
                                .thenComparingInt(Comparison::multipleMatchRows));
                result.addAll(pair.stream().limit(candidatePairs).toList());
                List<String> common =
                        left.columns().stream()
                                .map(Column::name)
                                .filter(
                                        name ->
                                                name.toLowerCase(Locale.ROOT)
                                                        .replaceAll("[^a-z0-9]", "")
                                                        .matches(".*(id|key|ref|accession).*"))
                                .filter(
                                        name ->
                                                right.columns().stream()
                                                        .anyMatch(
                                                                column ->
                                                                        column.name().equals(name)))
                                .toList();
                if (common.size() > 1)
                    result.add(compare(tables, left.file(), common, right.file(), common));
            }
        return result;
    }

    private boolean candidate(Column column, int rows) {
        String name = column.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return column.sampleDistinct() > 1
                && (name.contains("id")
                        || name.contains("key")
                        || name.contains("ref")
                        || name.contains("accession")
                        || column.sampleDistinct() * 2 >= rows);
    }

    public static Table table(List<Table> tables, String file) {
        return tables.stream()
                .filter(table -> table.file().equals(file))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown CSV file: " + file));
    }

    public static void validateColumns(Table table, List<String> columns) {
        if (columns == null || columns.isEmpty())
            throw new IllegalArgumentException("Select source columns for " + table.file());
        Set<String> available =
                new LinkedHashSet<>(table.columns().stream().map(Column::name).toList());
        Set<String> missing = new LinkedHashSet<>(columns);
        missing.removeAll(available);
        if (!missing.isEmpty())
            throw new IllegalArgumentException(
                    "Unknown source columns "
                            + missing
                            + " in "
                            + table.file()
                            + "; available columns="
                            + available
                            + ". Select existing columns; omit temporal matching when no related"
                            + " timestamp exists.");
    }

    public static String stagingKey(Map<String, ?> row, List<String> columns) {
        List<String> parts = key(row, columns);
        if (parts == null) return null;
        StringBuilder encoded = new StringBuilder();
        for (String part : parts) encoded.append(part.length()).append(':').append(part);
        return encoded.toString();
    }

    public static List<String> key(Map<String, ?> row, List<String> columns) {
        if (row == null || columns == null || columns.isEmpty()) return null;
        List<String> result = new ArrayList<>();
        for (String column : columns) {
            Object value = row.get(column);
            if (value == null || value.toString().isBlank()) return null;
            result.add(value.toString().trim());
        }
        return result;
    }
}
