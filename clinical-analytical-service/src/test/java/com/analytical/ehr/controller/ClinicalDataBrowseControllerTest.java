package com.analytical.ehr.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClinicalDataBrowseControllerTest {
    @Mock NamedParameterJdbcTemplate jdbc;
    @Test void exposesAllowlistedTablesAndPseudonymousPatientLabel() {
        var controller=new ClinicalDataBrowseController(jdbc);
        assertEquals(List.of("fact_amr"), controller.tables().stream().map(t -> t.get("name")).toList());
        assertTrue(controller.tables().get(0).get("columnLabels").toString().contains("Age group"));
        assertTrue(controller.tables().get(0).get("columnLabels").toString().contains("AST conflict"));
        assertFalse(controller.tables().stream().anyMatch(t -> t.get("name").equals("dim_patient")));
    }
    @Test void rejectsUnknownTables() {
        var controller=new ClinicalDataBrowseController(jdbc);
        assertThrows(ResponseStatusException.class,()->controller.browse("pg_catalog.pg_tables",0,50,"","","asc",Map.of()));
    }
    @Test void relatedResultsKeepDatasetAndPatientIdentity() {
        when(jdbc.queryForList(anyString(),any(MapSqlParameterSource.class))).thenReturn(List.of());
        new ClinicalDataBrowseController(jdbc).related(1L);
        verify(jdbc).queryForList(argThat(query -> query.contains("f.job_id=root.job_id")
                && query.contains("f.patient_id=root.patient_id")
                && query.contains("root.is_active=true and f.is_active=true")),any(MapSqlParameterSource.class));
    }
    @Test void boundsPageSizeAndScopesFactRowsToActiveDatasets() {
        when(jdbc.queryForObject(anyString(),any(MapSqlParameterSource.class),eq(Long.class))).thenReturn(0L);
        when(jdbc.queryForList(anyString(),any(MapSqlParameterSource.class))).thenReturn(List.of());
        var controller=new ClinicalDataBrowseController(jdbc);
        var result=controller.browse("fact_amr",0,1000,"","","asc",Map.of());
        assertEquals(200,result.get("size"));
        verify(jdbc).queryForList(contains("f.is_active=true"),any(MapSqlParameterSource.class));
        verify(jdbc).queryForObject(contains("join dim_patient"),any(MapSqlParameterSource.class),eq(Long.class));
    }
}
