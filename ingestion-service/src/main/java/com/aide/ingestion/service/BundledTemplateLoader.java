package com.aide.ingestion.service;

import com.aide.ingestion.dto.TemplateDto;
import com.aide.ingestion.entity.IngestionTemplate;
import com.aide.ingestion.repository.IngestionTemplateRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class BundledTemplateLoader implements ApplicationRunner {
    private final IngestionTemplateRepository repository;
    private final ObjectMapper mapper;

    @Override
    public void run(ApplicationArguments arguments) throws Exception {
        var resources =
                new PathMatchingResourcePatternResolver()
                        .getResources("classpath:templates/mappings/*.json");
        for (var resource : resources) {
            TemplateDto template;
            try (var input = resource.getInputStream()) {
                template = mapper.readValue(input, TemplateDto.class);
            }
            if (template.getMappingPlan() == null
                    || template.getMappingPlan().getVersion() != 1
                    || template.getFingerprint() == null
                    || template.getFingerprint().isBlank()) {
                throw new IllegalStateException(
                        "Invalid bundled mapping: " + resource.getFilename());
            }
            // Preserve administrator edits when the application restarts.
            if (repository.existsById(template.getTemplateId())) continue;
            repository.save(
                    IngestionTemplate.builder()
                            .templateId(template.getTemplateId())
                            .domain(template.getDomain())
                            .displayName(template.getDisplayName())
                            .description(template.getDescription())
                            .fingerprint(template.getFingerprint())
                            .transformerCode(template.getMappingPlan().getTransformerScript())
                            .mappingPlan(mapper.writeValueAsString(template.getMappingPlan()))
                            .isApproved(Boolean.TRUE.equals(template.getIsApproved()))
                            .build());
            log.info(
                    "Loaded bundled mapping templateId={} domain={}",
                    template.getTemplateId(),
                    template.getDomain());
        }
    }
}
