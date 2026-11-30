package com.aide.ingestion.reader;

import com.aide.ingestion.dto.MappingPlanDto;

import lombok.extern.slf4j.Slf4j;

import org.apache.commons.csv.CSVParser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Component
@Slf4j
public class ZipArchiveSampler {

    @Autowired private com.aide.ingestion.service.ClinicalBundlePreview clinicalBundlePreview;
    @Autowired private ClinicalArchiveCatalog archiveCatalog;

    @Value("${ingestion.zip.max-entry-bytes:8589934592}")
    private long maxEntryBytes;

    @Value("${ingestion.zip.max-total-bytes:12884901888}")
    private long maxTotalBytes;

    public List<String> listCsvMemberNames(File zipFile) throws Exception {
        List<String> names = new ArrayList<>();
        try (java.util.zip.ZipFile archive =
                new java.util.zip.ZipFile(zipFile, StandardCharsets.UTF_8)) {
            Enumeration<? extends ZipEntry> entries = archive.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = Path.of(entry.getName()).getFileName().toString();
                if (name.toLowerCase(Locale.ROOT).endsWith(".csv")) names.add(name);
            }
        }
        return names;
    }

    public List<List<String>> readMemberSchemas(File zipFile, Map<String, ?> parserSettings)
            throws IOException {
        List<List<String>> schemas = new ArrayList<>();
        try (var archive = new java.util.zip.ZipFile(zipFile, StandardCharsets.UTF_8)) {
            var entries = archive.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (entry.isDirectory()
                        || !entry.getName().toLowerCase(Locale.ROOT).endsWith(".csv")) continue;
                try (InputStream input = archive.getInputStream(entry)) {
                    byte[] prefix = readHeaderPrefix(input, 65_536);
                    String header =
                            new String(prefix, StandardCharsets.UTF_8)
                                    .lines()
                                    .findFirst()
                                    .orElse("");
                    try (Reader reader =
                                    new InputStreamReader(
                                            new SequenceInputStream(
                                                    new ByteArrayInputStream(prefix), input),
                                            StandardCharsets.UTF_8);
                            CSVParser parser =
                                    CsvParsing.format(
                                                    CsvParsing.delimiter(header, parserSettings),
                                                    parserSettings)
                                            .parse(reader)) {
                        schemas.add(CsvParsing.headers(parser));
                    }
                }
            }
        }
        if (schemas.isEmpty()) throw new IllegalArgumentException("Archive contains no CSV tables");
        return schemas;
    }

    public static class ZipSampleResult {
        public List<String> fileNames = new ArrayList<>();
        public Map<String, List<String>> headersByFile = new LinkedHashMap<>();
        public List<Map<String, Object>> sampleBundles = new ArrayList<>();
        public String detectedPreset;
    }

    public ZipSampleResult inspectAndSample(
            File zipFile, int maxRows, MappingPlanDto mappingPlan, Map<String, ?> parserSettings)
            throws Exception {
        if (mappingPlan == null || mappingPlan.getDrivingFile() == null)
            throw new IllegalArgumentException(
                    "Select the clinical source layout before constructing a preview");
        ZipSampleResult result = new ZipSampleResult();
        var tables = archiveCatalog.inspect(zipFile, parserSettings);
        com.aide.ingestion.service.ClinicalSourceLayout.validate(mappingPlan, tables);
        for (var table : tables) {
            result.fileNames.add(table.file());
            result.headersByFile.put(
                    table.file(),
                    table.columns().stream().map(ClinicalArchiveCatalog.Column::name).toList());
        }
        result.detectedPreset = "CLINICAL";
        result.sampleBundles =
                clinicalBundlePreview.sample(zipFile, mappingPlan, maxRows, parserSettings);
        return result;
    }

    private byte[] readHeaderPrefix(InputStream input, int maxBytes) throws IOException {
        ByteArrayOutputStream prefix = new ByteArrayOutputStream(Math.min(maxBytes, 4096));
        while (prefix.size() < maxBytes) {
            int next = input.read();
            if (next < 0) break;
            prefix.write(next);
            if (next == '\n') break;
        }
        return prefix.toByteArray();
    }

    public File unpackZipToDirectory(File zipFile, File targetDir) throws Exception {
        if (!targetDir.exists()) {
            targetDir.mkdirs();
        }
        final int MAX_ENTRIES = 50;

        int entryCount = 0;
        long totalBytes = 0;

        try (ZipInputStream zis =
                new ZipInputStream(new FileInputStream(zipFile), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                entryCount++;
                if (entryCount > MAX_ENTRIES) {
                    throw new SecurityException(
                            "Archive contains too many entries (exceeds limit of "
                                    + MAX_ENTRIES
                                    + ")");
                }
                String safeName = Path.of(entry.getName()).getFileName().toString();
                File outFile = new File(targetDir, safeName);
                try (OutputStream os = new FileOutputStream(outFile)) {
                    byte[] buffer = new byte[8192];
                    int len;
                    long entryBytes = 0;
                    while ((len = zis.read(buffer)) > 0) {
                        entryBytes += len;
                        totalBytes += len;
                        if (entryBytes > maxEntryBytes) {
                            throw new SecurityException(
                                    "Archive entry exceeds configured max size limit of "
                                            + maxEntryBytes
                                            + " bytes");
                        }
                        if (totalBytes > maxTotalBytes) {
                            throw new SecurityException(
                                    "Archive uncompressed size exceeds configured max limit of "
                                            + maxTotalBytes
                                            + " bytes");
                        }
                        os.write(buffer, 0, len);
                    }
                }
                zis.closeEntry();
            }
        }
        return targetDir;
    }
}
