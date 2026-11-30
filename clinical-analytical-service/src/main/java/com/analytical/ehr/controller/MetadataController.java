package com.analytical.ehr.controller;

import com.analytical.ehr.dto.DropdownResponse;
import com.analytical.ehr.dto.SchemaMetadataResponse;
import com.analytical.ehr.service.SchemaMetadataService;
import com.analytical.ehr.util.MetadataProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Controller for EHR metadata dropdown options. */
@RestController
@RequestMapping("/api/clinical/metadata")
@RequiredArgsConstructor
@Slf4j
public class MetadataController {
    private final com.analytical.ehr.service.IngestionRecordMetadata ingestionRecordMetadata;

    @Qualifier("ehrMetadataProviderMap")
    private final Map<String, MetadataProvider> metadataProviderMap;

    private final SchemaMetadataService schemaMetadataService;

    @GetMapping("/{type}")
    public ResponseEntity<List<DropdownResponse<String, String>>> getMetadata(
            @PathVariable String type) {
        log.info("Fetching EHR metadata for type: {}", type);
        MetadataProvider provider = metadataProviderMap.get(type.toLowerCase());
        if (provider == null) {
            log.error("Invalid EHR metadata type: {}", type);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        try {
            return ResponseEntity.ok(provider.getMetadata());
        } catch (Exception e) {
            log.warn("Error fetching EHR metadata for type: {}, returning empty list", type, e);
            return ResponseEntity.ok(List.of());
        }
    }

    /** Returns schema metadata for the EHR database. */
    @GetMapping("/schema")
    public ResponseEntity<SchemaMetadataResponse> getSchemaMetadata(
            @RequestParam(name = "includeExtras", defaultValue = "false") boolean includeExtras) {
        log.info("Fetching EHR schema metadata (includeExtras={})", includeExtras);
        var schema = schemaMetadataService.fetchSchema(includeExtras);
        schema.setIngestionRecord(
                ingestionRecordMetadata.describe(
                        com.analytical.ehr.dto.ingest.CanonicalClinicalRecordDto.class,
                        java.util.Set.of("jobId", "loadedBy")));
        return ResponseEntity.ok(schema);
    }

    /** Returns distinct ground-truth categorical values for EHR. */
    @GetMapping("/values")
    public ResponseEntity<Map<String, List<String>>> getGroundTruthValues() {
        log.info("Fetching EHR ground truth categorical values");
        return ResponseEntity.ok(schemaMetadataService.fetchGroundTruthValues());
    }
}
