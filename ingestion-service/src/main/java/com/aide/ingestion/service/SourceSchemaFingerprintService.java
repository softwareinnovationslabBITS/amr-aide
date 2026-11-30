package com.aide.ingestion.service;

import com.aide.ingestion.reader.CsvTableReader;
import com.aide.ingestion.reader.ZipArchiveSampler;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SourceSchemaFingerprintService {
    private final CsvTableReader csvReader;
    private final ZipArchiveSampler zipSampler;
    private final com.aide.ingestion.reader.XlsxTableReader xlsxReader;

    public String fingerprint(File file, Map<String, ?> parserSettings) throws Exception {
        String name = file.getName().toLowerCase(Locale.ROOT);
        List<String> schemaItems;
        if (name.endsWith(".zip")) {
            schemaItems =
                    zipSampler.readMemberSchemas(file, parserSettings).stream()
                            .map(this::fingerprint)
                            .toList();
        } else if (name.endsWith(".xlsx")) {
            schemaItems = xlsxReader.readHeaders(file);
        } else {
            schemaItems = csvReader.readHeaders(file, parserSettings);
        }
        return fingerprint(schemaItems);
    }

    public String fingerprint(Collection<String> items) {
        try {
            List<String> sorted = new ArrayList<>(items == null ? List.of() : items);
            sorted.sort(String.CASE_INSENSITIVE_ORDER);
            String normalized = String.join("|", sorted).toLowerCase(Locale.ROOT);
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(normalized.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte value : digest) result.append(String.format("%02x", value));
            return result.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("Could not fingerprint the source schema", exception);
        }
    }
}
