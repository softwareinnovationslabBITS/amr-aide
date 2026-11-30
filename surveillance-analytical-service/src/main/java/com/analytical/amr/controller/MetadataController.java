package com.analytical.amr.controller;

import com.analytical.amr.dto.DropdownResponse;
import com.analytical.amr.dto.SchemaMetadataResponse;
import com.analytical.amr.service.SchemaMetadataService;
import com.analytical.amr.util.MetadataProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Controller for serving metadata (dropdown options).
 *
 * @author vishrut.bhushan
 * @version 2.0
 */
@RestController
@RequestMapping("/api/surveillance/metadata")
@RequiredArgsConstructor
@Slf4j
public class MetadataController {
    private final com.analytical.amr.service.IngestionRecordMetadata ingestionRecordMetadata;

    @Qualifier("customMetadataProviderMap")
    private final Map<String, MetadataProvider> metadataProviderMap;

    private final SchemaMetadataService schemaMetadataService;

    /** Returns dropdown options for the given metadata type. */
    @GetMapping("/{type}")
    public ResponseEntity<List<DropdownResponse<String, String>>> getMetadata(
            @PathVariable String type) {
        log.info("Fetching metadata for type: {}", type);
        MetadataProvider provider = metadataProviderMap.get(type.toLowerCase());
        if (provider == null) {
            log.error("Invalid metadata type: {}", type);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        try {
            return ResponseEntity.ok(provider.getMetadata());
        } catch (Exception e) {
            log.error("Error fetching metadata for type: {}", type, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /** Returns schema metadata for the AMR database. */
    @GetMapping("/schema")
    public ResponseEntity<SchemaMetadataResponse> getSchemaMetadata(
            @RequestParam(name = "includeExtras", defaultValue = "false") boolean includeExtras) {
        log.info("Fetching AMR schema metadata (includeExtras={})", includeExtras);
        var schema = schemaMetadataService.fetchSchema(includeExtras);
        schema.setIngestionRecord(
                ingestionRecordMetadata.describe(
                        com.analytical.amr.dto.ingest.CanonicalSurveillanceRecordDto.class,
                        java.util.Set.of("sourceUploadId", "createdBy")));
        return ResponseEntity.ok(schema);
    }

    /** Returns distinct ground-truth categorical values. */
    @GetMapping("/values")
    public ResponseEntity<Map<String, List<String>>> getGroundTruthValues() {
        log.info("Fetching AMR ground truth categorical values");
        return ResponseEntity.ok(schemaMetadataService.fetchGroundTruthValues());
    }
}
