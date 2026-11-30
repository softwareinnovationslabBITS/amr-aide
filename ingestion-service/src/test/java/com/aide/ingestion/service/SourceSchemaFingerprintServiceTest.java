package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;

import com.aide.ingestion.reader.ZipArchiveSampler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class SourceSchemaFingerprintServiceTest {
    @TempDir Path directory;
    private final SourceSchemaFingerprintService service =
            new SourceSchemaFingerprintService(null, new ZipArchiveSampler(), null);

    @Test
    void archiveFingerprintUsesTableSchemasRatherThanFilenames() throws Exception {
        Path original = archive("original.zip", "cohort.csv", "patient_id,organism\n1,E coli\n");
        Path renamed =
                archive("renamed.zip", "unfamiliar-name.csv", "organism,patient_id\nE coli,1\n");
        Path changed =
                archive("changed.zip", "cohort.csv", "patient_id,antibiotic\n1,Ampicillin\n");
        assertEquals(
                service.fingerprint(original.toFile(), Map.of()),
                service.fingerprint(renamed.toFile(), Map.of()));
        assertNotEquals(
                service.fingerprint(original.toFile(), Map.of()),
                service.fingerprint(changed.toFile(), Map.of()));
    }

    private Path archive(String filename, String member, String csv) throws Exception {
        Path path = directory.resolve(filename);
        try (var output = new ZipOutputStream(Files.newOutputStream(path))) {
            output.putNextEntry(new ZipEntry(member));
            output.write(csv.getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }
        return path;
    }
}
