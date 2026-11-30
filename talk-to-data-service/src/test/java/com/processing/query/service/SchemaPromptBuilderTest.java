package com.processing.query.service;

import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.dto.SchemaTable;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SchemaPromptBuilderTest {
    private final SchemaPromptBuilder builder = new SchemaPromptBuilder();

    @Test
    void clinicalContextExplainsCultureAndReadingIdentity() {
        String prompt = builder.buildSchemaDdl(schema("fact_amr"));
        assertTrue(prompt.contains("DISTINCT (job_id, patient_id, culture_order_id)"));
        assertTrue(prompt.contains("NOT the culture"));
        assertTrue(prompt.contains("excluding null/conflicted readings"));
        assertFalse(prompt.contains("Join antibiotic_result"));
    }

    @Test
    void surveillanceContextExplainsCompositeJoinWithoutClinicalTables() {
        String prompt = builder.buildSchemaDdl(schema("isolate"));
        assertTrue(prompt.contains("BOTH isolate_id and year"));
        assertFalse(prompt.contains("Clinical record grain"));
    }

    private SchemaMetadataResponse schema(String table) {
        return SchemaMetadataResponse.builder().tables(List.of(
                SchemaTable.builder().name(table).columns(List.of()).build())).build();
    }
}
