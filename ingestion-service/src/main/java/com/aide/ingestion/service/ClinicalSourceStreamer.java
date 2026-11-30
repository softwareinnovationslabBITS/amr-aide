package com.aide.ingestion.service;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.reader.CsvTableReader;
import com.aide.ingestion.reader.ZipArchiveSampler;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.*;
import java.util.function.Consumer;

/** Streams source-preserving Clinical bundles using bounded staging lookups. */
@Service
@RequiredArgsConstructor
public class ClinicalSourceStreamer {
    private final ClinicalJoinIndexService clinicalJoinIndex;
    private final ClinicalBundleBuilder clinicalBundleBuilder;
    private final ClinicalJoinBatchLoader clinicalJoinBatchLoader;
    private final CsvTableReader csvReader;
    private final ZipArchiveSampler zipSampler;
    private final ObjectMapper objectMapper;

    @Value("${ingestion.join.lookup-batch-rows:50}")
    private int joinLookupBatchRows = 50;

    public void stream(
            File zipFile,
            String jobId,
            String domain,
            MappingPlanDto plan,
            Map<String, ?> settings,
            int skipRows,
            Consumer<Map<String, Object>> rowConsumer)
            throws Exception {
        if (plan == null || plan.getDrivingFile() == null)
            throw new IllegalArgumentException("An approved clinical source layout is required");
        if (joinLookupBatchRows < 1)
            throw new IllegalStateException("Join lookup chunk size must be positive");
        File targetDir = new File(zipFile.getParentFile(), "unpacked_" + jobId);
        zipSampler.unpackZipToDirectory(zipFile, targetDir);
        Map<String, File> sources = new LinkedHashMap<>();
        try (var paths = java.nio.file.Files.walk(targetDir.toPath())) {
            paths.filter(java.nio.file.Files::isRegularFile)
                    .forEach(path -> sources.put(path.getFileName().toString(), path.toFile()));
        }
        clinicalJoinIndex.clear(jobId);
        for (var join : ClinicalSourceLayout.ordered(plan)) {
            File related = sources.get(join.getSourceFile());
            if (related == null)
                throw new IllegalArgumentException(
                        "Selected clinical CSV is missing: " + join.getSourceFile());
            clinicalJoinIndex.build(
                    jobId, domain, join.getRelation(), related, join.getRelatedKeys(), settings);
        }
        File driving = sources.get(plan.getDrivingFile());
        if (driving == null) throw new IllegalArgumentException("Selected driving CSV is missing");
        List<Map<String, String>> chunk = new ArrayList<>();
        java.util.function.Consumer<List<Map<String, String>>> consume =
                rows -> {
                    List<Map<String, Object>> resolved = new ArrayList<>();
                    rows.forEach(
                            row ->
                                    resolved.add(
                                            new LinkedHashMap<>(
                                                    Map.of("cohort", new LinkedHashMap<>(row)))));
                    for (var join : ClinicalSourceLayout.ordered(plan)) {
                        List<Map<String, String>> parents = new ArrayList<>();
                        for (var bundle : resolved) {
                            Object parent = bundle.get(join.getParentRelation());
                            if (!(parent instanceof Map<?, ?> map))
                                throw new IllegalArgumentException(
                                        "Clinical parent must be an object");
                            Map<String, String> values = new LinkedHashMap<>();
                            map.forEach(
                                    (key, value) -> {
                                        if (value != null)
                                            values.put(key.toString(), value.toString());
                                    });
                            parents.add(values);
                        }
                        var related = clinicalJoinBatchLoader.load(jobId, join, parents);
                        for (int i = 0; i < resolved.size(); i++) {
                            var parent = parents.get(i);
                            var matches =
                                    related.getOrDefault(
                                            ClinicalJoinBatchLoader.key(parent, join), List.of());
                            resolved.get(i)
                                    .put(
                                            join.getRelation(),
                                            ClinicalJoinRows.resolve(
                                                    join, parent, matches, objectMapper));
                        }
                    }
                    for (int i = 0; i < rows.size(); i++) {
                        var related = resolved.get(i);
                        var bundle =
                                clinicalBundleBuilder.build(
                                        plan,
                                        rows.get(i),
                                        (join, parent) -> related.get(join.getRelation()));
                        rowConsumer.accept(bundle);
                    }
                };
        csvReader.streamRows(
                driving,
                skipRows,
                settings,
                row -> {
                    Map<String, String> values = new LinkedHashMap<>();
                    row.forEach(
                            (key, value) -> {
                                if (value != null) values.put(key, value.toString());
                            });
                    chunk.add(values);
                    if (chunk.size() >= joinLookupBatchRows) {
                        consume.accept(chunk);
                        chunk.clear();
                    }
                });
        if (!chunk.isEmpty()) consume.accept(chunk);
    }
}
