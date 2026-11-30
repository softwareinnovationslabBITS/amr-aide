package com.aide.ingestion.controller;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.dto.TaxonomyDrugDto;
import com.aide.ingestion.dto.TaxonomyGeneDto;
import com.aide.ingestion.dto.TaxonomyPathogenDto;
import com.aide.ingestion.dto.TemplateDto;
import com.aide.ingestion.entity.IngestionTemplate;
import com.aide.ingestion.entity.TaxonomyDrugMapping;
import com.aide.ingestion.entity.TaxonomyGeneMapping;
import com.aide.ingestion.entity.TaxonomyPathogenMapping;
import com.aide.ingestion.repository.IngestionTemplateRepository;
import com.aide.ingestion.service.TaxonomyReferenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Admin management REST controller for:
 * - Antibiotic taxonomies and WHO AWaRe classifications
 * - Pathogen taxonomies (species, genus, family)
 * - Approved Ingestion Templates
 */
@RestController
@RequestMapping("/api/ingestion")
@RequiredArgsConstructor
@Slf4j
public class TaxonomyAdminController {

    private final TaxonomyReferenceService referenceService;
    private final IngestionTemplateRepository templateRepository;
    private final com.aide.ingestion.service.GroovySandboxRunner sandboxRunner;

    // Drug and WHO AWaRe taxonomy endpoints

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/taxonomies/drugs")
    public ResponseEntity<List<TaxonomyDrugMapping>> listDrugs() {
        return ResponseEntity.ok(referenceService.getAllDrugs());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/taxonomies/drugs")
    public ResponseEntity<TaxonomyDrugMapping> createOrUpdateDrug(@RequestBody TaxonomyDrugDto dto) {
        log.info("Saving drug taxonomy: {} -> {}", dto.getAliasName(), dto.getCanonicalName());
        TaxonomyDrugMapping saved = referenceService.saveDrug(dto);
        return ResponseEntity.ok(saved);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/taxonomies/drugs/{id}")
    public ResponseEntity<Map<String, String>> deleteDrug(@PathVariable Long id) {
        referenceService.deleteDrug(id);
        return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Drug mapping removed"));
    }

    // Pathogen taxonomy endpoints

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/taxonomies/pathogens")
    public ResponseEntity<List<TaxonomyPathogenMapping>> listPathogens() {
        return ResponseEntity.ok(referenceService.getAllPathogens());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/taxonomies/pathogens")
    public ResponseEntity<TaxonomyPathogenMapping> createOrUpdatePathogen(@RequestBody TaxonomyPathogenDto dto) {
        log.info("Saving pathogen taxonomy: {} -> {}", dto.getAliasSpecies(), dto.getCanonicalSpecies());
        TaxonomyPathogenMapping saved = referenceService.savePathogen(dto);
        return ResponseEntity.ok(saved);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/taxonomies/pathogens/{id}")
    public ResponseEntity<Map<String, String>> deletePathogen(@PathVariable Long id) {
        referenceService.deletePathogen(id);
        return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Pathogen mapping removed"));
    }

    // Resistance gene taxonomy endpoints

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/taxonomies/genes")
    public ResponseEntity<List<TaxonomyGeneMapping>> listGenes() {
        return ResponseEntity.ok(referenceService.getAllGenes());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/taxonomies/genes")
    public ResponseEntity<TaxonomyGeneMapping> createOrUpdateGene(@RequestBody TaxonomyGeneDto dto) {
        log.info("Saving gene taxonomy: {} -> {}", dto.getAliasName(), dto.getCanonicalName());
        TaxonomyGeneMapping saved = referenceService.saveGene(dto);
        return ResponseEntity.ok(saved);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/taxonomies/genes/{id}")
    public ResponseEntity<Map<String, String>> deleteGene(@PathVariable Long id) {
        referenceService.deleteGene(id);
        return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Gene mapping removed"));
    }

    // Ingestion template management endpoints

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/templates")
    public ResponseEntity<List<TemplateDto>> listTemplates(@RequestParam(value = "domain", required = false) String domain) {
        List<IngestionTemplate> templates = (domain != null && !domain.isBlank())
                ? templateRepository.findByDomain(domain.toUpperCase().trim())
                : templateRepository.findAll();

        List<TemplateDto> dtos = templates.stream().map(t -> TemplateDto.builder()
                .templateId(t.getTemplateId())
                .domain(t.getDomain())
                .displayName(t.getDisplayName())
                .description(t.getDescription())
                .fingerprint(t.getFingerprint())
                .transformerCode(t.getTransformerCode())
                .mappingPlan(readMappingPlan(t.getMappingPlan()))
                .usageCount(t.getUsageCount())
                .isApproved(t.getIsApproved())
                .updatedAt(t.getUpdatedAt())
                .build()).collect(Collectors.toList());

        return ResponseEntity.ok(dtos);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/templates")
    public ResponseEntity<?> saveTemplate(@RequestBody TemplateDto dto) {
        log.info("Saving ingestion template {}", dto.getTemplateId());
        if (dto.getMappingPlan() == null && (dto.getTransformerCode() == null || dto.getTransformerCode().isBlank())) {
            return ResponseEntity.badRequest().body(Map.of("error", "A mapping plan or transformer code is required"));
        }
        if (dto.getMappingPlan() != null) {
            if (dto.getMappingPlan().getVersion() != 1) return ResponseEntity.badRequest().body(Map.of("error", "Unsupported mapping plan version"));
            if (dto.getMappingPlan().getTransformerScript() != null && !dto.getMappingPlan().getTransformerScript().isBlank()) {
                try { sandboxRunner.compile(dto.getMappingPlan().getTransformerScript()); }
                catch (Exception ex) { return ResponseEntity.badRequest().body(Map.of("error", "Invalid or unsafe transformer script: " + ex.getMessage())); }
            }
        } else {
            try { sandboxRunner.compile(dto.getTransformerCode()); }
            catch (Exception ex) { return ResponseEntity.badRequest().body(Map.of("error", "Invalid or unsafe transformer script: " + ex.getMessage())); }
        }

        IngestionTemplate entity = IngestionTemplate.builder()
                .templateId(dto.getTemplateId().trim())
                .domain(dto.getDomain().toUpperCase(Locale.ROOT).trim())
                .displayName(dto.getDisplayName().trim())
                .description(dto.getDescription())
                .fingerprint(dto.getFingerprint() != null ? dto.getFingerprint() : "FP_" + dto.getTemplateId())
                .transformerCode(dto.getMappingPlan() != null ? dto.getMappingPlan().getTransformerScript() : dto.getTransformerCode())
                .mappingPlan(writeMappingPlan(dto.getMappingPlan()))
                .isApproved(dto.getIsApproved() != null ? dto.getIsApproved() : false)
                .updatedAt(LocalDateTime.now())
                .build();

        IngestionTemplate saved = templateRepository.save(entity);
        return ResponseEntity.ok(TemplateDto.builder()
                .templateId(saved.getTemplateId())
                .domain(saved.getDomain())
                .displayName(saved.getDisplayName())
                .description(saved.getDescription())
                .fingerprint(saved.getFingerprint())
                .transformerCode(saved.getTransformerCode())
                .mappingPlan(readMappingPlan(saved.getMappingPlan()))
                .usageCount(saved.getUsageCount())
                .isApproved(saved.getIsApproved())
                .updatedAt(saved.getUpdatedAt())
                .build());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/templates/{templateId}")
    public ResponseEntity<Map<String, String>> deleteTemplate(@PathVariable String templateId) {
        templateRepository.deleteById(templateId);
        return ResponseEntity.ok(Map.of("status", "SUCCESS", "message", "Template removed"));
    }

    private MappingPlanDto readMappingPlan(String json) {
        if (json == null || json.isBlank()) return null;
        try { return new com.fasterxml.jackson.databind.ObjectMapper().readValue(json, MappingPlanDto.class); }
        catch (Exception ex) { throw new IllegalStateException("Stored mapping plan is invalid", ex); }
    }

    private String writeMappingPlan(MappingPlanDto plan) {
        if (plan == null) return null;
        try { return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(plan); }
        catch (Exception ex) { throw new IllegalArgumentException("Mapping plan cannot be serialized", ex); }
    }
}

