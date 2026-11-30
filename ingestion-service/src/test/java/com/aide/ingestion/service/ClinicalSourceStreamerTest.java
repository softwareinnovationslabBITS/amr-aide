package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aide.ingestion.dto.MappingJoinDto;
import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.reader.CsvTableReader;
import com.aide.ingestion.reader.ZipArchiveSampler;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class ClinicalSourceStreamerTest {
    @TempDir Path temporary;

    @Test
    void resumesDrivingRowsAndLoadsCompanionsByChunkWithoutOverwritingSource() throws Exception {
        var archive = temporary.resolve("source.zip");
        try (var output = new ZipOutputStream(Files.newOutputStream(archive))) {
            output.putNextEntry(new ZipEntry("tests.csv"));
            output.write(
                    "person,value\n0000,skipped\n0001,first\n0002,second\n0003,third\n"
                            .getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
            output.putNextEntry(new ZipEntry("context.csv"));
            output.write("pid,value\n".getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }
        var index = mock(ClinicalJoinIndexService.class);
        var loader = mock(ClinicalJoinBatchLoader.class);
        var join =
                MappingJoinDto.builder()
                        .relation("context")
                        .sourceFile("context.csv")
                        .drivingKeys(List.of("person"))
                        .relatedKeys(List.of("pid"))
                        .cardinality(MappingJoinDto.Cardinality.ONE)
                        .build();
        when(loader.load(anyString(), eq(join), anyList()))
                .thenAnswer(
                        call -> {
                            List<Map<String, String>> parents = call.getArgument(2);
                            Map<String, List<Map<String, String>>> result = new LinkedHashMap<>();
                            for (var parent : parents) {
                                result.put(
                                        ClinicalJoinBatchLoader.key(parent, join),
                                        List.of(
                                                Map.of(
                                                        "pid",
                                                        parent.get("person"),
                                                        "value",
                                                        "companion")));
                            }
                            return result;
                        });
        var sampler = new ZipArchiveSampler();
        ReflectionTestUtils.setField(sampler, "maxEntryBytes", 1024L * 1024);
        ReflectionTestUtils.setField(sampler, "maxTotalBytes", 1024L * 1024);
        var streamer =
                new ClinicalSourceStreamer(
                        index,
                        new ClinicalBundleBuilder(),
                        loader,
                        new CsvTableReader(),
                        sampler,
                        new ObjectMapper());
        ReflectionTestUtils.setField(streamer, "joinLookupBatchRows", 2);
        var plan = MappingPlanDto.builder().drivingFile("tests.csv").joins(List.of(join)).build();
        List<Map<String, Object>> bundles = new ArrayList<>();
        streamer.stream(archive.toFile(), "job", "CLINICAL", plan, Map.of(), 1, bundles::add);
        assertEquals(3, bundles.size());
        assertEquals(Map.of("person", "0001", "value", "first"), bundles.get(0).get("cohort"));
        assertEquals(Map.of("pid", "0001", "value", "companion"), bundles.get(0).get("context"));
        verify(loader, times(2)).load(eq("job"), eq(join), anyList());
        verify(index).clear("job");
        verify(index)
                .build(
                        eq("job"),
                        eq("CLINICAL"),
                        eq("context"),
                        any(),
                        eq(List.of("pid")),
                        eq(Map.of()));
    }
}
