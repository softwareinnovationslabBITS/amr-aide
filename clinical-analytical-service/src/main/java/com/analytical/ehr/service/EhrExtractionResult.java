package com.analytical.ehr.service;

import java.nio.file.Path;
import java.util.Map;

/**
 * Result container for ZIP extraction path and required files.
 */
final class EhrExtractionResult {
    final Path tempDir;
    final Map<String, Path> requiredFiles;

    EhrExtractionResult(Path tempDir, Map<String, Path> requiredFiles) {
        this.tempDir = tempDir;
        this.requiredFiles = requiredFiles;
    }
}
