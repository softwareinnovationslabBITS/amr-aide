package com.aide.ingestion.tools;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class FrameworkCodeKnowledgeToolTest {

    private FrameworkCodeKnowledgeTool knowledgeTool;

    @BeforeEach
    void setUp() {
        knowledgeTool =
                new FrameworkCodeKnowledgeTool();
    }

    @Test
    void indexesCoreFrameworkMethods() {
        String overview = knowledgeTool.getAvailableHelpersOverview();

        assertNotNull(overview);
        assertTrue(overview.contains("extractYear"));
        assertTrue(overview.contains("findVal"));
        assertTrue(overview.contains("unpivotAntibiotics"));
    }

    @Test
    void preservesOverloadedHelperSignatures() {
        String source = knowledgeTool.lookupHelperCode("findVal");
        assertTrue(source.indexOf("findVal(") != source.lastIndexOf("findVal("));
        assertTrue(knowledgeTool.getAvailableHelpersOverview().contains("public Object findVal("));
    }

    @Test
    void returnsSourceCodeForKnownHelperMethod() {
        String code = knowledgeTool.lookupHelperCode("extractYear");

        assertNotNull(code);
        assertTrue(code.contains("extractYear"));
        assertTrue(code.contains("1900"));
        assertTrue(code.contains("2100"));
    }

    @Test
    void returnsDocumentationForKnownHelperMethod() {
        String doc = knowledgeTool.lookupHelperDoc("extractYear");

        assertNotNull(doc);
        assertFalse(doc.isBlank());
        assertTrue(doc.toLowerCase().contains("year"));
    }

    @Test
    void providesTargetedHelperCodeForWideAstMatrix() {
        ColumnSemanticAnalyzerTool.ColumnSemanticsReport report =
                ColumnSemanticAnalyzerTool.ColumnSemanticsReport.builder()
                        .wideAstMatrix(true)
                        .dateColumns(List.of("spec_date"))
                        .pairedAstFamilies(Map.of("AMP", List.of("AMP_MIC", "AMP_RIS")))
                        .build();

        String targeted = knowledgeTool.getTargetedHelperCode(report);

        assertTrue(targeted.contains("unpivotAntibiotics"));
        assertTrue(targeted.contains("extractYear"));
    }

    @Test
    void retrievesRelevantMethodCodeForDiagnostics() {
        String error = "Cannot find matching method extractYear for argument types";
        String relevant = knowledgeTool.getRelevantMethodCodeForError(error);

        assertTrue(relevant.contains("extractYear"));
    }

    @Test
    void returnsDomainValidationAndEnrichmentRules() {
        String survValidation = knowledgeTool.lookupValidationRules("SURVEILLANCE");
        String clinValidation = knowledgeTool.lookupValidationRules("CLINICAL");

        assertTrue(survValidation.contains("isolateId"));
        assertTrue(clinValidation.contains("cultureOrderId"));

        String survEnrichment = knowledgeTool.lookupEnrichmentRules("SURVEILLANCE");
        assertTrue(survEnrichment.contains("AWaRe"));
    }
}
