package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aide.ingestion.entity.IngestionTemplate;
import com.aide.ingestion.repository.IngestionTemplateRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class BundledTemplateLoaderTest {
    @Test
    void loadsStructuredMappingsWithClinicalSourceSelections() throws Exception {
        var repository = mock(IngestionTemplateRepository.class);
        var mapper = new ObjectMapper();
        new BundledTemplateLoader(repository, mapper).run(null);
        var templates = ArgumentCaptor.forClass(IngestionTemplate.class);
        verify(repository, atLeastOnce()).save(templates.capture());
        for (var template : templates.getAllValues()) {
            var plan = mapper.readTree(template.getMappingPlan());
            assertEquals(1, plan.path("version").asInt());
            assertFalse(plan.path("transformerScript").asText().isBlank());
            assertEquals(plan.path("transformerScript").asText(), template.getTransformerCode());
            if ("CLINICAL".equals(template.getDomain())) {
                assertFalse(plan.path("drivingFile").asText().isBlank());
                assertFalse(plan.path("fieldSources").isEmpty());
            }
        }
    }

    @Test
    void preservesPreviouslySavedAdministratorMappings() throws Exception {
        var repository = mock(IngestionTemplateRepository.class);
        when(repository.existsById(anyString())).thenReturn(true);
        new BundledTemplateLoader(repository, new ObjectMapper()).run(null);
        verify(repository, never()).save(any());
    }
}
