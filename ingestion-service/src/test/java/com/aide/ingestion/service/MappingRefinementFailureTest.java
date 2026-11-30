package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aide.ingestion.dto.*;
import com.aide.ingestion.repository.IngestionTemplateRepository;
import com.aide.ingestion.tools.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import java.util.*;

class MappingRefinementFailureTest {
    @Test
    void returnsFailedCandidateAndDiagnosticsWithoutApproval() throws Exception {
        var reference = mock(TaxonomyReferenceService.class);
        var ai = mock(MappingAiService.class);
        var preview = mock(MappingPreviewService.class);
        when(reference.getReferenceMaps()).thenReturn(Map.of());
        when(ai.refineTransformerWithAI(any())).thenReturn("class Candidate {}");
        when(ai.fixScriptWithAI(anyString(), anyString(), any(), anyInt()))
                .thenReturn("class RepairedCandidate {}");
        when(preview.executePreview(any(), any(), any(), anyString()))
                .thenThrow(new IllegalArgumentException("cultureDescription must be a scalar"));
        var service =
                new AgenticMapperService(
                        mock(IngestionTemplateRepository.class),
                        reference,
                        ai,
                        preview,
                        new ObjectMapper(),
                        mock(TargetDbCatalogService.class),
                        mock(SourceSchemaFingerprintService.class),
                        mock(ColumnSemanticAnalyzerTool.class),
                        mock(SandboxDiagnosticTool.class),
                        mock(FrameworkCodeKnowledgeTool.class));
        var request = new RefineMappingRequest();
        request.setDomain("CLINICAL");
        request.setCurrentScript("class Previous {}");
        request.setStagedFilePath("/shared/uploads/staging/source.zip");
        request.setSampleRows(List.of(Map.of()));
        request.setMappingPlan(MappingPlanDto.builder().build());
        var response = service.refineMapping(request);
        assertTrue(response.isNeedsUserGuidance());
        assertFalse(response.getMappingPlan().getValidation().isPassed());
        assertNull(response.getMappingApprovalId());
        assertTrue(response.getTransformerScript().contains("RepairedCandidate"));
        assertTrue(response.getDiagnosticAlert().contains("cultureDescription"));
    }
}
