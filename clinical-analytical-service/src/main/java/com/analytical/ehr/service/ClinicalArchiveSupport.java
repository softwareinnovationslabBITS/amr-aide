package com.analytical.ehr.service;

import com.analytical.ehr.util.EhrIngestionConstants;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static com.analytical.ehr.service.ClinicalCsvSupport.*;

@Slf4j
final class ClinicalArchiveSupport {
    private ClinicalArchiveSupport() { }



    static final String KEY_COHORT = "cohort";
    static final String KEY_DEMOGRAPHICS = "demographics";
    static final String KEY_WARD = "ward";
    static final String KEY_RESISTANCE = "resistance";
    static final String KEY_EXPOSURE = "exposure";
    static final String KEY_PRIOR = "prior";

    static EhrExtractionResult extractRequiredCsvFiles(Path zipPath) throws IOException {
        return extractRequiredCsvFiles(zipPath, Collections.emptyMap());
    }

    static EhrExtractionResult extractRequiredCsvFiles(Path zipPath, Map<String, String> columnMapping) throws IOException {
        if (!Files.exists(zipPath) || !Files.isRegularFile(zipPath)) {
            throw new IOException("ZIP file not found: " + zipPath);
        }

        Path parent = zipPath.getParent() == null ? Path.of(".") : zipPath.getParent();
        Path tempDir = parent.resolve("ehr-unpack-" + UUID.randomUUID());
        Files.createDirectories(tempDir);

        Map<String, Path> required = new HashMap<>();

        String userCohort = columnMapping != null ? columnMapping.get("file.cohort") : null;
        String userDemo = columnMapping != null ? columnMapping.get("file.demographics") : null;
        String userWard = columnMapping != null ? columnMapping.get("file.ward") : null;
        String userRes = columnMapping != null ? columnMapping.get("file.resistance") : null;
        String userExp = columnMapping != null ? columnMapping.get("file.exposure") : null;
        String userPrior = columnMapping != null ? columnMapping.get("file.prior") : null;

        try (ZipFile zipFile = new ZipFile(zipPath.toFile(), StandardCharsets.UTF_8)) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }

                String entryName = entry.getName();
                String entryFileName = Path.of(entryName).getFileName().toString();
                String lowerName = entryFileName.toLowerCase(Locale.ROOT);

                String matchedModality = null;
                if (!isBlank(userCohort) && entryFileName.equalsIgnoreCase(userCohort.trim())) {
                    matchedModality = KEY_COHORT;
                } else if (!isBlank(userDemo) && entryFileName.equalsIgnoreCase(userDemo.trim())) {
                    matchedModality = KEY_DEMOGRAPHICS;
                } else if (!isBlank(userWard) && entryFileName.equalsIgnoreCase(userWard.trim())) {
                    matchedModality = KEY_WARD;
                } else if (!isBlank(userRes) && entryFileName.equalsIgnoreCase(userRes.trim())) {
                    matchedModality = KEY_RESISTANCE;
                } else if (!isBlank(userExp) && entryFileName.equalsIgnoreCase(userExp.trim())) {
                    matchedModality = KEY_EXPOSURE;
                } else if (!isBlank(userPrior) && entryFileName.equalsIgnoreCase(userPrior.trim())) {
                    matchedModality = KEY_PRIOR;
                } else {
                    // Fallback to automatic pattern matching
                    if (lowerName.equals(EhrIngestionConstants.Parsing.FILE_COHORT.toLowerCase(Locale.ROOT))
                            || lowerName.equals("microbiology_cohort_deid_tj.csv")
                            || (lowerName.contains("cohort") && lowerName.endsWith(".csv"))) {
                        matchedModality = KEY_COHORT;
                    } else if (lowerName.equals(EhrIngestionConstants.Parsing.FILE_DEMOGRAPHICS.toLowerCase(Locale.ROOT))
                            || lowerName.equals("demographics_deid_tj.csv")
                            || (lowerName.contains("demographic") && lowerName.endsWith(".csv"))) {
                        matchedModality = KEY_DEMOGRAPHICS;
                    } else if (lowerName.equals(EhrIngestionConstants.Parsing.FILE_WARD.toLowerCase(Locale.ROOT))
                            || lowerName.equals("ward_type_deid_tj.csv")
                            || (lowerName.contains("ward") && lowerName.endsWith(".csv"))) {
                        matchedModality = KEY_WARD;
                    } else if (lowerName.equals(EhrIngestionConstants.Parsing.FILE_RESISTANCE.toLowerCase(Locale.ROOT))
                            || lowerName.equals("prior_micro_deid_tj.csv")
                            || ((lowerName.contains("resistance") || lowerName.contains("prior_micro")) && lowerName.endsWith(".csv"))) {
                        matchedModality = KEY_RESISTANCE;
                    } else if (lowerName.equals(EhrIngestionConstants.Parsing.FILE_EXPOSURE.toLowerCase(Locale.ROOT))
                            || lowerName.equals("prior_abx_deid_tj.csv")
                            || ((lowerName.contains("exposure") || lowerName.contains("prior_abx")) && lowerName.endsWith(".csv"))) {
                        matchedModality = KEY_EXPOSURE;
                    } else if (lowerName.equals(EhrIngestionConstants.Parsing.FILE_PRIOR.toLowerCase(Locale.ROOT))
                            || lowerName.equals("prior_org_deid_tj.csv")
                            || ((lowerName.contains("prior_org") || lowerName.contains("prior_infect")) && lowerName.endsWith(".csv"))) {
                        matchedModality = KEY_PRIOR;
                    }
                }

                if (matchedModality == null) {
                    continue;
                }

                Path target = tempDir.resolve(entryFileName).normalize();
                if (!target.startsWith(tempDir)) {
                    throw new IOException("Illegal ZIP entry path: " + entryName);
                }

                try (InputStream entryStream = zipFile.getInputStream(entry)) {
                    Files.copy(entryStream, target, StandardCopyOption.REPLACE_EXISTING);
                }
                required.put(matchedModality, target);
                required.put(entryFileName, target);
            }
        }

        List<String> missing = List.of(KEY_COHORT, KEY_DEMOGRAPHICS, KEY_WARD, KEY_RESISTANCE, KEY_EXPOSURE, KEY_PRIOR).stream()
                .filter(name -> !required.containsKey(name))
                .sorted(Comparator.naturalOrder())
                .toList();
        if (!missing.isEmpty()) {
            cleanupDirectory(tempDir);
            throw new IOException("ZIP is missing required CSV files for modalities: " + String.join(", ", missing));
        }

        return new EhrExtractionResult(tempDir, required);
    }

    static List<String> requiredCsvFilenames() {
        return List.of(
                EhrIngestionConstants.Parsing.FILE_COHORT,
                EhrIngestionConstants.Parsing.FILE_DEMOGRAPHICS,
                EhrIngestionConstants.Parsing.FILE_WARD,
                EhrIngestionConstants.Parsing.FILE_RESISTANCE,
                EhrIngestionConstants.Parsing.FILE_EXPOSURE,
                EhrIngestionConstants.Parsing.FILE_PRIOR
        );
    }

    static void cleanupDirectory(Path directory) {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try {
            try (var paths = Files.walk(directory)) {
                paths.sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ex) {
                            log.debug("Failed to delete temp path {}: {}", path, ex.getMessage());
                        }
                    });
            }
        } catch (IOException ex) {
            log.debug("Failed to cleanup temp directory {}: {}", directory, ex.getMessage());
        }
    }
}
