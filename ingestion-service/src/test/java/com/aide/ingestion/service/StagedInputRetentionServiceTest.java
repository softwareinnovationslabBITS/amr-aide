package com.aide.ingestion.service;

import com.aide.ingestion.repository.DataUploadJobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StagedInputRetentionServiceTest {
    @TempDir Path tempDir;
    private DataUploadJobRepository jobRepository;
    private StagedInputRetentionService service;
    private Path stagingRoot;

    @BeforeEach
    void setUp() throws Exception {
        jobRepository = mock(DataUploadJobRepository.class);
        service = new StagedInputRetentionService(jobRepository, mock(JdbcTemplate.class));
        stagingRoot = Files.createDirectories(tempDir.resolve("staging"));
        setField("uploadDir", tempDir.toString());
        setField("unclaimedRetentionHours", 1);
    }

    @Test
    void explicitlyDiscardsOnlyAnUnsubmittedStagedFile() throws Exception {
        UUID id = UUID.randomUUID();
        Path staged = Files.writeString(stagingRoot.resolve(id + "_source.csv"), "data");
        when(jobRepository.existsByFilePath(staged.toAbsolutePath().normalize().toString())).thenReturn(false);

        assertTrue(service.discardUnclaimedStagedFile(id.toString()));
        assertFalse(Files.exists(staged));
    }

    @Test
    void refusesToDiscardAnUploadReferencedByAJob() throws Exception {
        UUID id = UUID.randomUUID();
        Path staged = Files.writeString(stagingRoot.resolve(id + "_source.csv"), "data");
        when(jobRepository.existsByFilePath(staged.toAbsolutePath().normalize().toString())).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> service.discardUnclaimedStagedFile(id.toString()));
        assertTrue(Files.exists(staged));
    }

    @Test
    void expiresOldUnclaimedFilesButLeavesRecentFilesAlone() throws Exception {
        UUID expiredId = UUID.randomUUID();
        Path expired = Files.writeString(stagingRoot.resolve(expiredId + "_old.csv"), "old");
        Files.setLastModifiedTime(expired, FileTime.from(Instant.now().minusSeconds(7200)));
        UUID recentId = UUID.randomUUID();
        Path recent = Files.writeString(stagingRoot.resolve(recentId + "_new.csv"), "new");
        when(jobRepository.existsByFilePath(expired.toAbsolutePath().normalize().toString())).thenReturn(false);
        when(jobRepository.existsByFilePath(recent.toAbsolutePath().normalize().toString())).thenReturn(false);

        service.cleanExpiredUnclaimedStagedFiles();

        assertFalse(Files.exists(expired));
        assertTrue(Files.exists(recent));
    }

    @Test
    void expirationRetainsOldFilesClaimedBySubmittedJobs() throws Exception {
        UUID id = UUID.randomUUID();
        Path submitted = Files.writeString(stagingRoot.resolve(id + "_submitted.csv"), "data");
        Files.setLastModifiedTime(submitted, FileTime.from(Instant.now().minusSeconds(7200)));
        when(jobRepository.existsByFilePath(submitted.toAbsolutePath().normalize().toString())).thenReturn(true);

        service.cleanExpiredUnclaimedStagedFiles();

        assertTrue(Files.exists(submitted));
    }

    private void setField(String fieldName, Object value) throws Exception {
        Field field = StagedInputRetentionService.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(service, value);
    }
}
