package com.analytical.amr.controller;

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
class SurveillanceDataBrowseControllerTest {
    @Mock NamedParameterJdbcTemplate jdbc;
    @Test void exposesOnlyAllowlistedDomainTables() {
        var controller=new SurveillanceDataBrowseController(jdbc);
        assertEquals(List.of("isolate"), controller.tables().stream().map(t -> t.get("name")).toList());
        assertTrue(controller.tables().get(0).get("columnLabels").toString().contains("Country"));
        assertFalse(controller.tables().stream().anyMatch(t -> t.get("name").equals("country")));
    }
    @Test void rejectsUnknownTables() {
        var controller=new SurveillanceDataBrowseController(jdbc);
        assertThrows(ResponseStatusException.class,()->controller.browse("information_schema",0,50,"","","asc",null,Map.of()));
    }
    @Test void boundsPageSizeAndScopesIsolatesToActiveRecords() {
        when(jdbc.queryForObject(anyString(),any(MapSqlParameterSource.class),eq(Long.class))).thenReturn(0L);
        when(jdbc.queryForList(anyString(),any(MapSqlParameterSource.class))).thenReturn(List.of());
        var controller=new SurveillanceDataBrowseController(jdbc);
        var result=controller.browse("isolate",0,5000,"","","asc",null,Map.of());
        assertEquals(200,result.get("size"));
        verify(jdbc).queryForList(contains("is_active=true and i.is_deleted=false"),any(MapSqlParameterSource.class));
        verify(jdbc).queryForObject(contains("join country"),any(MapSqlParameterSource.class),eq(Long.class));
    }
}
