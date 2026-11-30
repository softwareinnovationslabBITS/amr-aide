package com.aide.ingestion.tools;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ColumnSemanticAnalyzerToolTest {

    private ColumnSemanticAnalyzerTool analyzer;

    @BeforeEach
    void setUp() {
        analyzer = new ColumnSemanticAnalyzerTool();
    }

    @Test
    void detectsDateColumnsAndExtractsSampleValues() {
        List<String> headers = List.of("isolate_id", "spec_date", "organism");
        List<Map<String, Object>> sampleRows = List.of(
                Map.of("isolate_id", "ISO-001", "spec_date", "2024-05-12", "organism", "Escherichia coli"),
                Map.of("isolate_id", "ISO-002", "spec_date", "2024-06-18", "organism", "Klebsiella pneumoniae")
        );

        ColumnSemanticAnalyzerTool.ColumnSemanticsReport report = analyzer.analyze(headers, sampleRows, "SURVEILLANCE");

        assertTrue(report.getDateColumns().contains("spec_date"));
        assertEquals("2024-05-12", report.getSampleDateValues().get("spec_date"));
        assertTrue(report.getCandidateYearColumns().contains("spec_date"));
        assertTrue(report.getIdentifierColumns().contains("isolate_id"));
        assertTrue(report.getOrganismColumns().contains("organism"));
    }

    @Test
    void detectsExplicitYearColumnsEvenWithoutDateStrings() {
        List<String> headers = List.of("Patient_ID", "Year", "Pathogen");
        List<Map<String, Object>> sampleRows = List.of(
                Map.of("Patient_ID", 101, "Year", 2023, "Pathogen", "Pseudomonas aeruginosa")
        );

        ColumnSemanticAnalyzerTool.ColumnSemanticsReport report = analyzer.analyze(headers, sampleRows, "SURVEILLANCE");

        assertTrue(report.getCandidateYearColumns().contains("Year"));
        String prompt = report.toPromptGuidance();
        assertTrue(prompt.contains("Year"));
        assertTrue(prompt.contains("extractYear(val)"));
    }

    @Test
    void identifiesWideAstMatrixWithPairedSuffixes() {
        List<String> headers = List.of(
                "isolate_id",
                "AMP_MIC", "AMP_RIS",
                "CIP_MIC", "CIP_RIS",
                "GEN_MIC", "GEN_RIS",
                "MEM_MIC", "MEM_RIS"
        );
        List<Map<String, Object>> sampleRows = List.of(
                Map.of("isolate_id", "ISO-01", "AMP_MIC", "<=2", "AMP_RIS", "S")
        );

        ColumnSemanticAnalyzerTool.ColumnSemanticsReport report = analyzer.analyze(headers, sampleRows, "SURVEILLANCE");

        assertTrue(report.isWideAstMatrix());
        assertEquals(4, report.getPairedAstFamilies().size());
        assertTrue(report.getPairedAstFamilies().containsKey("AMP"));
        assertTrue(report.getPairedAstFamilies().containsKey("CIP"));
        assertTrue(report.getPairedAstFamilies().containsKey("GEN"));
        assertTrue(report.getPairedAstFamilies().containsKey("MEM"));

        String guidance = report.toPromptGuidance();
        assertTrue(guidance.contains("Wide AST Matrix"));
        assertTrue(guidance.contains("unpivotAntibiotics"));
    }

    @Test
    void handlesNullAndEmptyInputsResiliently() {
        ColumnSemanticAnalyzerTool.ColumnSemanticsReport report = analyzer.analyze(null, null, "CLINICAL");

        assertNotNull(report);
        assertFalse(report.isWideAstMatrix());
        assertTrue(report.getDateColumns().isEmpty());
        assertTrue(report.getIdentifierColumns().isEmpty());
    }
}
