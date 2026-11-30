package com.aide.ingestion.tools;

import static org.junit.jupiter.api.Assertions.*;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.service.GroovySandboxRunner;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class SandboxDiagnosticToolTest {

    private SandboxDiagnosticTool diagnosticTool;

    @BeforeEach
    void setUp() {
        GroovySandboxRunner sandboxRunner = new GroovySandboxRunner();
        // Invoke package-private initialization of semaphore permits
        try {
            var method = GroovySandboxRunner.class.getDeclaredMethod("initializeWorkerPermits");
            method.setAccessible(true);
            method.invoke(sandboxRunner);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        FrameworkCodeKnowledgeTool knowledgeTool =
                new FrameworkCodeKnowledgeTool();
        diagnosticTool = new SandboxDiagnosticTool(sandboxRunner, knowledgeTool);
    }

    @Test
    void rejectsEmptyOrNullTransformerScript() {
        MappingPlanDto plan = MappingPlanDto.builder().transformerScript("").build();

        SandboxDiagnosticTool.DiagnosticReport report =
                diagnosticTool.diagnose(plan, List.of(), Map.of(), "SURVEILLANCE", null);

        assertFalse(report.isSuccess());
        assertTrue(report.getErrorMessage().contains("No Groovy transformer script provided"));
    }

    @Test
    void capturesCompilationErrorsWithRemediationTrace() {
        String invalidScript =
                """
                class BrokenTransformer extends com.aide.ingestion.transform.BaseDataTransformer {
                    def invalid syntax here !@@#
                }
                """;
        MappingPlanDto plan = MappingPlanDto.builder().transformerScript(invalidScript).build();

        SandboxDiagnosticTool.DiagnosticReport report =
                diagnosticTool.diagnose(plan, List.of(), Map.of(), "SURVEILLANCE", null);

        assertFalse(report.isSuccess());
        assertTrue(report.getErrorMessage().contains("Compilation Error"));
        assertNotNull(report.getRepairPromptTrace());
    }

    @Test
    void diagnosesEmptyOutputRecordsWithSemanticHint() {
        String discardingScript =
                """
                class EmptyTransformer extends com.aide.ingestion.transform.BaseDataTransformer {
                    @Override
                    List<Map<String, Object>> transform(Map<String, Object> record, Map<String, Object> referenceMaps) {
                        return []
                    }
                }
                """;
        MappingPlanDto plan = MappingPlanDto.builder().transformerScript(discardingScript).build();
        List<Map<String, Object>> sampleRows =
                List.of(Map.of("SPEC_DATE", "2024-01-15", "ISOLATE", "ISO-1"));
        ColumnSemanticAnalyzerTool.ColumnSemanticsReport semantics =
                ColumnSemanticAnalyzerTool.ColumnSemanticsReport.builder()
                        .candidateYearColumns(List.of("SPEC_DATE"))
                        .sampleDateValues(Map.of("SPEC_DATE", "2024-01-15"))
                        .build();

        SandboxDiagnosticTool.DiagnosticReport report =
                diagnosticTool.diagnose(plan, sampleRows, Map.of(), "SURVEILLANCE", semantics);

        assertFalse(report.isSuccess());
        assertTrue(report.getRepairPromptTrace().contains("0 valid canonical rows were produced"));
        assertTrue(report.getRepairPromptTrace().contains("SPEC_DATE"));
    }

    @Test
    void passesValidSurveillanceScript() {
        String validScript =
                """
                class ValidTransformer extends com.aide.ingestion.transform.BaseDataTransformer {
                    @Override
                    List<Map<String, Object>> transform(Map<String, Object> record, Map<String, Object> referenceMaps) {
                        return [[
                            isolateId: "ISO-100",
                            species: "Escherichia coli",
                            country: "USA",
                            year: 2024,
                            results: [[antibiotic: "Ciprofloxacin", interpretation: "RESISTANT"]]
                        ]]
                    }
                }
                """;
        MappingPlanDto plan = MappingPlanDto.builder().transformerScript(validScript).build();
        List<Map<String, Object>> sampleRows =
                List.of(
                        Map.of(
                                "id",
                                "ISO-100",
                                "organism",
                                "Escherichia coli",
                                "country",
                                "USA",
                                "year",
                                "2024"));

        SandboxDiagnosticTool.DiagnosticReport report =
                diagnosticTool.diagnose(plan, sampleRows, Map.of(), "SURVEILLANCE", null);

        assertTrue(report.isSuccess());
        assertEquals(1, report.getProducedRows());
        assertEquals(1, report.getEvaluatedRows());
    }
}
