package com.processing.query.service;

import com.processing.query.dto.QueryExecutionRequest;
import com.processing.query.dto.QueryExecutionResponse;
import com.processing.query.dto.SchemaColumn;
import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.dto.SchemaTable;
import com.processing.query.model.QueryDomain;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

class DatabaseInspectionServiceTest {
    @Test
    void unmatchedPrefixFindsBoundedCandidatesFromAllTokens() {
        MetadataCache metadata = new MetadataCache();
        metadata.update(QueryDomain.SURVEILLANCE, SchemaMetadataResponse.builder()
                .tables(List.of(SchemaTable.builder().name("pathogen")
                        .columns(List.of(SchemaColumn.builder().name("species").build())).build()))
                .build());
        DomainQueryClient client = mock(DomainQueryClient.class);
        when(client.execute(eq(QueryDomain.SURVEILLANCE), any())).thenReturn(
                QueryExecutionResponse.builder().rows(List.of()).build(),
                QueryExecutionResponse.builder().rows(List.of(Map.of("species", "Escherichia coli"))).build());
        var result = new DatabaseInspectionService(metadata, client)
                .getUniqueValues(QueryDomain.SURVEILLANCE, "pathogen", "species", "E. coli", 100);
        var captor = org.mockito.ArgumentCaptor.forClass(QueryExecutionRequest.class);
        verify(client, times(2)).execute(eq(QueryDomain.SURVEILLANCE), captor.capture());
        assertTrue(captor.getAllValues().get(0).getSql().contains("ILIKE 'E. coli%'"));
        String candidateSql = captor.getAllValues().get(1).getSql();
        assertTrue(candidateSql.contains("ILIKE '%E%' AND CAST(species AS TEXT) ILIKE '%coli%'"));
        assertTrue(candidateSql.endsWith("LIMIT 51"));
        assertEquals(List.of("Escherichia coli"), result.get("uniqueValues"));
        assertTrue(result.get("note").toString().contains("Candidate"));
    }

    @Test
    void prefixEscapesLiteralQuotesAndWildcards() {
        MetadataCache metadata = new MetadataCache();
        metadata.update(QueryDomain.CLINICAL, SchemaMetadataResponse.builder()
                .tables(List.of(SchemaTable.builder().name("dim_antibiotic")
                        .columns(List.of(SchemaColumn.builder().name("antibiotic_name").build())).build()))
                .build());
        DomainQueryClient client = mock(DomainQueryClient.class);
        when(client.execute(eq(QueryDomain.CLINICAL), any())).thenReturn(
                QueryExecutionResponse.builder().rows(List.of(Map.of("antibiotic_name", "matched"))).build());
        new DatabaseInspectionService(metadata, client)
                .getUniqueValues(QueryDomain.CLINICAL, "dim_antibiotic", "antibiotic_name", "A'_%", 5);
        var captor = org.mockito.ArgumentCaptor.forClass(QueryExecutionRequest.class);
        verify(client).execute(eq(QueryDomain.CLINICAL), captor.capture());
        assertTrue(captor.getValue().getSql().contains("ILIKE 'A''\\_\\%%'"));
        assertTrue(captor.getValue().getSql().endsWith("LIMIT 6"));
    }

    @Test
    void sampleRowsProjectsMetadataColumnsAndFiltersInactiveDatasets() {
        MetadataCache metadata = new MetadataCache();
        metadata.update(QueryDomain.SURVEILLANCE, SchemaMetadataResponse.builder()
                .domain("SURVEILLANCE")
                .tables(List.of(SchemaTable.builder()
                        .name("isolate")
                        .type("table")
                        .columns(List.of(
                                SchemaColumn.builder().name("isolate_id").build(),
                                SchemaColumn.builder().name("species").build(),
                                SchemaColumn.builder().name("is_active").build()))
                        .build()))
                .build());
        DomainQueryClient client = mock(DomainQueryClient.class);
        when(client.execute(eq(QueryDomain.SURVEILLANCE), any())).thenReturn(QueryExecutionResponse.builder()
                .columns(List.of("isolate_id", "species", "is_active"))
                .rows(List.of(Map.of("isolate_id", 1, "species", "E. coli", "is_active", true)))
                .rowCount(1)
                .build());

        DatabaseInspectionService service = new DatabaseInspectionService(metadata, client);
        service.sampleRows(QueryDomain.SURVEILLANCE, "isolate", 10);

        var requestCaptor = org.mockito.ArgumentCaptor.forClass(QueryExecutionRequest.class);
        verify(client).execute(eq(QueryDomain.SURVEILLANCE), requestCaptor.capture());
        String sql = requestCaptor.getValue().getSql();
        assertTrue(sql.contains("\"isolate_id\", \"species\", \"is_active\""), sql);
        assertTrue(sql.contains("WHERE is_active = TRUE"), sql);
        assertTrue(sql.endsWith("LIMIT 5"), sql);
        assertFalse(sql.contains("SELECT *"), sql);
    }
    @Test
    void reportsTruncationAndLimitsReturnedValues() {
        MetadataCache metadata = new MetadataCache();
        metadata.update(QueryDomain.SURVEILLANCE, SchemaMetadataResponse.builder()
                .tables(List.of(SchemaTable.builder().name("country")
                        .columns(List.of(SchemaColumn.builder().name("name").build())).build())).build());
        DomainQueryClient client = mock(DomainQueryClient.class);
        when(client.execute(eq(QueryDomain.SURVEILLANCE), any())).thenReturn(
                QueryExecutionResponse.builder().rows(List.of(Map.of("name", "A"),
                        Map.of("name", "B"), Map.of("name", "C"))).build());
        var result = new DatabaseInspectionService(metadata, client)
                .getUniqueValues(QueryDomain.SURVEILLANCE, "country", "name", null, 2);
        assertEquals(List.of("A", "B"), result.get("uniqueValues"));
        assertEquals(true, result.get("truncated"));
        assertEquals(2, result.get("count"));
        assertEquals("unfiltered", result.get("scope"));
        var captor = org.mockito.ArgumentCaptor.forClass(QueryExecutionRequest.class);
        verify(client).execute(eq(QueryDomain.SURVEILLANCE), captor.capture());
        assertTrue(captor.getValue().getSql().endsWith("LIMIT 3"));
    }

}
