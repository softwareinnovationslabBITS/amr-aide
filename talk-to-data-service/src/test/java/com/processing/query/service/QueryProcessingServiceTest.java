package com.processing.query.service;

import com.processing.query.dto.LlmSqlRequest;
import com.processing.query.dto.LlmSqlResponse;
import com.processing.query.dto.QueryRequest;
import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.dto.SqlValidationResult;
import com.processing.query.model.QueryDomain;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QueryProcessingServiceTest {
    @Test
    void unchangedRepairStopsBeforeAnotherExecution() {
        MetadataCache metadata = mock(MetadataCache.class);
        SchemaPromptBuilder schemaBuilder = mock(SchemaPromptBuilder.class);
        LlmClient llm = mock(LlmClient.class);
        DomainGuardrailService guardrail = mock(DomainGuardrailService.class);
        QueryPreparationService preparation = mock(QueryPreparationService.class);
        SqlValidator validator = mock(SqlValidator.class);
        DomainQueryClient client = mock(DomainQueryClient.class);
        QueryProcessingService service = new QueryProcessingService(metadata, mock(MetadataSyncService.class),
                schemaBuilder, validator, llm, client, guardrail,
                mock(DatabaseInspectionService.class), mock(QueryConversationService.class), preparation);
        ReflectionTestUtils.setField(service, "defaultMaxRows", 500);
        ReflectionTestUtils.setField(service, "maxRetries", 5);
        QueryRequest request = new QueryRequest();
        request.setDomain(QueryDomain.SURVEILLANCE);
        request.setQuestion("Count available isolates");
        String sql = "SELECT count(*) FROM isolate";
        when(guardrail.evaluate(anyString(), any())).thenReturn(
                DomainGuardrailService.GuardrailResult.builder().allowed(true).build());
        when(metadata.get(QueryDomain.SURVEILLANCE)).thenReturn(Optional.of(
                SchemaMetadataResponse.builder().tables(List.of()).build()));
        when(schemaBuilder.buildSchemaDdl(any())).thenReturn("schema");
        when(preparation.prepare(any(), any(), eq("schema"), anyInt(), anyInt())).thenReturn(
                new QueryPreparationService.Preparation(sql, null, null, List.of(), List.of(), List.of()));
        when(validator.validate(eq(sql), any(), anyInt())).thenReturn(
                SqlValidationResult.builder().sql(sql).warnings(List.of()).build());
        when(client.execute(any(), any())).thenThrow(new IllegalStateException("Invalid aggregate"));
        when(llm.repairSql(any())).thenReturn(LlmSqlResponse.builder().sql("\n" + sql + "\n").build());

        var error = assertThrows(IllegalStateException.class, () -> service.execute(request, "17"));
        assertTrue(error.getMessage().contains("unchanged query"));
        verify(client, times(1)).execute(any(), any());
        verify(llm, times(1)).repairSql(any());
    }

    @Test
    void fallbackGenerationUsesOwnedHistory() {
        assertPreviousSql("SELECT owned_record FROM isolate");
    }

    @Test
    void newConversationIgnoresClientSuppliedHistory() {
        assertPreviousSql(null);
    }

    private void assertPreviousSql(String storedSql) {
        MetadataCache metadata = mock(MetadataCache.class);
        SchemaPromptBuilder schemaBuilder = mock(SchemaPromptBuilder.class);
        LlmClient llm = mock(LlmClient.class);
        DomainGuardrailService guardrail = mock(DomainGuardrailService.class);
        QueryConversationService conversations = mock(QueryConversationService.class);
        QueryPreparationService preparation = mock(QueryPreparationService.class);
        QueryProcessingService service = new QueryProcessingService(metadata, mock(MetadataSyncService.class),
                schemaBuilder, mock(SqlValidator.class), llm, mock(DomainQueryClient.class), guardrail,
                mock(DatabaseInspectionService.class), conversations, preparation);
        ReflectionTestUtils.setField(service, "defaultMaxRows", 500);
        ReflectionTestUtils.setField(service, "maxTokensSql", 4096);
        QueryRequest request = new QueryRequest();
        request.setDomain(QueryDomain.SURVEILLANCE);
        request.setQuestion("Count available isolates");
        request.setPreviousSql("SELECT client_supplied_history");
        when(conversations.previousSql(request, "17")).thenReturn(storedSql);
        when(guardrail.evaluate(eq(request.getQuestion()), any())).thenReturn(
                DomainGuardrailService.GuardrailResult.builder().allowed(true).build());
        when(metadata.get(QueryDomain.SURVEILLANCE)).thenReturn(Optional.of(
                SchemaMetadataResponse.builder().tables(List.of()).build()));
        when(schemaBuilder.buildSchemaDdl(any())).thenReturn("schema");
        when(preparation.prepare(request, storedSql, "schema", 4096, 500)).thenReturn(
                new QueryPreparationService.Preparation(null, null, null, List.of(), List.of(), List.of()));
        when(llm.generateSql(any())).thenThrow(new IllegalStateException("Generation stopped"));

        assertThrows(IllegalStateException.class, () -> service.execute(request, "17"));
        ArgumentCaptor<LlmSqlRequest> capture = ArgumentCaptor.forClass(LlmSqlRequest.class);
        verify(llm).generateSql(capture.capture());
        assertEquals(storedSql, capture.getValue().getPreviousSql());
    }
}
