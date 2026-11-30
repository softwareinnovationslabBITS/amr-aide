package com.processing.query.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.processing.query.dto.LlmSqlRepairRequest;
import com.processing.query.dto.LlmSqlRequest;
import com.processing.query.dto.QueryRequest;
import com.processing.query.model.QueryDomain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LlmClientTest {
    private OllamaTextGenerationClient generation;
    private LlmClient client;

    @BeforeEach
    void setUp() {
        generation = mock(OllamaTextGenerationClient.class);
        client = new LlmClient(generation, mock(OllamaEmbeddingModel.class), new ObjectMapper());
        ReflectionTestUtils.setField(client, "sqlReasoningEnabled", true);
        ReflectionTestUtils.setField(client, "sqlOutputTokens", 4096);
        when(generation.generate(anyString(), eq(4096), eq("json"), eq(true)))
                .thenReturn("{\"sql\":\"SELECT label FROM observations ORDER BY label NULLS LAST\"}");
    }

    @Test
    void repairReceivesFailedSqlErrorQuestionAndSchemaWithoutReasoningLoop() {
        var request = LlmSqlRepairRequest.builder().question("List labels, null last")
                .failedSql("SELECT CASE WHEN label IS NULL THEN 2 ELSE label END FROM observations")
                .errorMessage("SQLSTATE 42804: CASE branches must have compatible types")
                .schemaDdl("observations(label TEXT)").build();
        when(generation.generate(anyString(), eq(4096), eq("json"), eq(false)))
                .thenReturn("{\"sql\":\"SELECT label FROM observations ORDER BY label NULLS LAST\"}");
        var result = client.repairSql(request);
        var prompt = ArgumentCaptor.forClass(String.class);
        verify(generation).generate(prompt.capture(), eq(4096), eq("json"), eq(false));
        assertTrue(prompt.getValue().contains(request.getFailedSql()));
        assertTrue(prompt.getValue().contains(request.getErrorMessage()));
        assertTrue(prompt.getValue().contains(request.getQuestion()));
        assertTrue(prompt.getValue().contains(request.getSchemaDdl()));
        assertTrue(prompt.getValue().contains("smallest valid change"));
        assertEquals("SELECT label FROM observations ORDER BY label NULLS LAST", result.getSql());
    }

    @Test
    void generationIncludesGenericTypeAndNullOrderingGuidance() {
        client.generateSql(LlmSqlRequest.builder().question("List labels")
                .schemaDdl("observations(label TEXT)").build());
        var prompt = ArgumentCaptor.forClass(String.class);
        verify(generation).generate(prompt.capture(), eq(4096), eq("json"), eq(true));
        assertTrue(prompt.getValue().contains("NULLS FIRST or NULLS LAST"));
        assertTrue(prompt.getValue().contains("CASE result branch must have compatible types"));
    }
    @Test
    void preparationReceivesTypeGuidanceBeforeProducingSql() {
        var llm = mock(LlmClient.class);
        when(llm.generate(anyString(), eq(4096), eq("json")))
                .thenReturn("{\"action\":\"sql\",\"sql\":\"SELECT label FROM observations\"}");
        var preparation = new QueryPreparationService(llm, mock(DatabaseInspectionService.class),
                mock(TaxonomyResolutionService.class), mock(VectorDbService.class), new ObjectMapper());
        var request = new QueryRequest();
        request.setQuestion("List labels, null last");
        request.setDomain(QueryDomain.CLINICAL);
        var result = preparation.prepare(request, null, "observations(label TEXT)", 4096, 100);
        var prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).generate(prompt.capture(), eq(4096), eq("json"));
        assertTrue(prompt.getValue().contains("NULLS FIRST or NULLS LAST"));
        assertTrue(prompt.getValue().contains("CASE result branches type-compatible"));
        assertEquals("SELECT label FROM observations", result.sql());
    }

    @Test
    void structuredSqlPreservesQuotedIdentifiersAndOperators() throws Exception {
        String sql = "SELECT \"label\" || 'suffix' FROM observations";
        when(generation.generate(anyString(), eq(4096), eq("json"), eq(true)))
                .thenReturn(new ObjectMapper().writeValueAsString(java.util.Map.of("sql", sql)));
        assertEquals(sql, client.generateSql(LlmSqlRequest.builder().question("List labels")
                .schemaDdl("observations(label TEXT)").build()).getSql());
    }

    @Test
    void malformedStructuredSqlIsRejectedWithoutRegexRewrite() {
        when(generation.generate(anyString(), eq(4096), eq("json"), eq(true)))
                .thenReturn("```sql SELECT label FROM observations ```");
        assertThrows(IllegalStateException.class, () -> client.generateSql(
                LlmSqlRequest.builder().question("List labels").schemaDdl("observations(label TEXT)").build()));
    }

    @Test
    void summaryReceivesSelectedDomainAndGroundedComparisonInstructions() {
        when(generation.generate(anyString(), eq(256), isNull(), eq(false))).thenReturn("Observed result");
        var rows = java.util.List.<java.util.Map<String, Object>>of(java.util.Map.of("rate", 16.39));
        client.summarize(com.processing.query.dto.LlmSummaryRequest.builder()
                .domain("SURVEILLANCE").question("Which group is higher?")
                .sql("SELECT rate FROM observations").rows(rows).build());
        var prompt = ArgumentCaptor.forClass(String.class);
        verify(generation).generate(prompt.capture(), eq(256), isNull(), eq(false));
        assertTrue(prompt.getValue().contains("returned SURVEILLANCE data"));
        assertTrue(prompt.getValue().contains("16.39"));
        assertTrue(prompt.getValue().contains("small positive difference is still higher"));
        assertTrue(prompt.getValue().contains("Check every returned row"));
    }

}
