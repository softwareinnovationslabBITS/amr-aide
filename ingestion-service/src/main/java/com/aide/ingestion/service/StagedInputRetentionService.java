package com.aide.ingestion.service;

import com.aide.ingestion.entity.DataUploadJob;
import com.aide.ingestion.entity.UploadStatus;
import com.aide.ingestion.repository.DataUploadJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.DirectoryStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class StagedInputRetentionService {
    private final DataUploadJobRepository jobRepository;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Value("${file.upload.dir:/shared/uploads}") private String uploadDir;
    @Value("${ingestion.artifact.retention-days:30}") private int retentionDays;
    @Value("${ingestion.staged-upload.retention-hours:24}") private int unclaimedRetentionHours;


    public boolean discardUnclaimedStagedFile(String stagedFileId) {
        UUID stagedId;
        try {
            stagedId = UUID.fromString(stagedFileId);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid staged upload identifier");
        }
        Path stagedFile = findStagedFile(stagedId);
        if (stagedFile == null) return false;
        if (jobRepository.existsByFilePath(stagedFile.toString())) {
            throw new IllegalStateException("The staged upload belongs to a submitted ingestion job");
        }
        try {
            boolean removed = Files.deleteIfExists(stagedFile);
            if (removed) log.info("Discarded unsubmitted staged upload stagedFileId={}", stagedId);
            return removed;
        } catch (Exception exception) {
            log.warn("Could not discard staged upload stagedFileId={}: {}", stagedId, exception.getMessage());
            throw new IllegalStateException("Could not discard staged upload", exception);
        }
    }

    @Scheduled(fixedDelayString = "${ingestion.artifact.cleanup-interval-ms:3600000}")
    public void cleanExpiredUnclaimedStagedFiles() {
        Path stagingRoot = Path.of(uploadDir, "staging").toAbsolutePath().normalize();
        if (!Files.isDirectory(stagingRoot)) return;
        long expiresBefore = System.currentTimeMillis() - java.util.concurrent.TimeUnit.HOURS.toMillis(Math.max(1, unclaimedRetentionHours));
        try (DirectoryStream<Path> files = Files.newDirectoryStream(stagingRoot)) {
            for (Path candidate : files) {
                if (!Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS) || !isGeneratedStagedName(candidate.getFileName().toString())) continue;
                try {
                    if (Files.getLastModifiedTime(candidate, LinkOption.NOFOLLOW_LINKS).toMillis() >= expiresBefore) continue;
                    String normalizedPath = candidate.toAbsolutePath().normalize().toString();
                    if (jobRepository.existsByFilePath(normalizedPath)) continue;
                    if (Files.deleteIfExists(candidate)) {
                        log.info("Expired abandoned staged upload stagedFileId={} retentionHours={}",
                                stagedIdFromName(candidate.getFileName().toString()), unclaimedRetentionHours);
                    }
                } catch (Exception exception) {
                    log.warn("Could not clean abandoned staged upload file={}: {}", candidate.getFileName(), exception.getMessage());
                }
            }
        } catch (Exception exception) {
            log.warn("Could not scan staged uploads for expiration root={}: {}", stagingRoot, exception.getMessage());
        }
    }

    private Path findStagedFile(UUID stagedId) {
        Path stagingRoot = Path.of(uploadDir, "staging").toAbsolutePath().normalize();
        if (!Files.isDirectory(stagingRoot)) return null;
        String prefix = stagedId + "_";
        try (DirectoryStream<Path> files = Files.newDirectoryStream(stagingRoot)) {
            for (Path candidate : files) {
                if (candidate.getFileName().toString().startsWith(prefix)
                        && Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS)) {
                    Path normalized = candidate.toAbsolutePath().normalize();
                    return normalized.startsWith(stagingRoot) ? normalized : null;
                }
            }
        } catch (Exception exception) {
            log.warn("Could not locate staged upload stagedFileId={}: {}", stagedId, exception.getMessage());
        }
        return null;
    }

    private boolean isGeneratedStagedName(String fileName) {
        return stagedIdFromName(fileName) != null;
    }

    private String stagedIdFromName(String fileName) {
        int separator = fileName.indexOf('_');
        if (separator <= 0) return null;
        try {
            return UUID.fromString(fileName.substring(0, separator)).toString();
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    @Scheduled(fixedDelayString = "${ingestion.artifact.cleanup-interval-ms:3600000}")
    public void cleanTerminalArtifacts() {
        LocalDateTime before = LocalDateTime.now().minusDays(Math.max(1, retentionDays));
        List<DataUploadJob> candidates = jobRepository.findByStatusInAndUploadDateBefore(
                List.of(UploadStatus.Processed, UploadStatus.PartiallyProcessed, UploadStatus.Failed, UploadStatus.Cancelled, UploadStatus.Deleted), before);
        Path stagingRoot = Path.of(uploadDir, "staging").toAbsolutePath().normalize();
        for (DataUploadJob job : candidates) {
            try {
                Path stagedFile = Path.of(job.getFilePath()).toAbsolutePath().normalize();
                if (!stagedFile.startsWith(stagingRoot)) {
                    log.warn("Skipped artifact cleanup outside staging root job={}", job.getId());
                    continue;
                }
                jdbcTemplate.update("DELETE FROM ingestion_join_stage WHERE job_id = ?", job.getId().toString());
                Files.deleteIfExists(stagedFile);
                Path unpacked = stagingRoot.resolve("unpacked_" + job.getId()).normalize();
                if (unpacked.startsWith(stagingRoot) && Files.isDirectory(unpacked)) {
                    try (var paths = Files.walk(unpacked)) {
                        paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                            try { Files.deleteIfExists(path); }
                            catch (Exception exception) { throw new java.io.UncheckedIOException(new java.io.IOException(exception)); }
                        });
                    }
                }
                log.info("Removed expired staged artifacts job={} status={} retentionDays={}", job.getId(), job.getStatus(), retentionDays);
            } catch (Exception exception) {
                log.warn("Could not remove expired staged artifacts job={}: {}", job.getId(), exception.getMessage());
            }
        }
    }
}
