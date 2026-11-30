package com.processing.query.service;

import com.processing.query.dto.SchemaColumn;
import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.dto.SchemaRelationship;
import com.processing.query.dto.SchemaTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SqlLabelComparisonsTest {
    private final SqlValidator validator = new SqlValidator();
    private final SchemaMetadataResponse schema = SchemaMetadataResponse.builder()
            .tables(List.of(SchemaTable.builder().name("labels").columns(List.of(
                    column("label", false), column("external_ref", true),
                    column("sample_id", false), column("parent_ref", false))).build()))
            .relationships(List.of(SchemaRelationship.builder()
                    .table("labels").column("parent_ref")
                    .referencedTable("labels").referencedColumn("external_ref").build())).build();

    private static SchemaColumn column(String name, boolean primaryKey) {
        return SchemaColumn.builder().name(name).dataType("character varying")
                .primaryKey(primaryKey).build();
    }

    @Test
    void normalizesLabelEqualityAndInWithoutChangingLiteralContents() {
        var result = validator.validate(
                "SELECT l.label FROM labels l WHERE l.label = 'MiXeD' OR l.label IN ('A', 'b')", schema, 20);
        assertTrue(result.getSql().contains("LOWER(\"l\".label) = LOWER('MiXeD')"));
        assertTrue(result.getSql().contains("LOWER(\"l\".label) IN (LOWER('A'), LOWER('b'))"));
        assertTrue(result.getWarnings().contains("Text-label comparisons use case-insensitive equality."));
    }

    @Test
    void preservesPrimaryForeignAndNamedIdentifierKeys() {
        var result = validator.validate("SELECT label FROM labels WHERE external_ref = 'AbC'"
                + " AND sample_id = 'AbC' AND parent_ref IN ('AbC')", schema, 20);
        assertFalse(result.getSql().contains("LOWER("));
    }

    @Test
    void preservesColumnJoinsExplicitCaseFoldingAndWildcards() {
        var result = validator.validate("SELECT a.label FROM labels a JOIN labels b ON a.label = b.label"
                + " WHERE LOWER(a.label) = LOWER('MiXeD') AND a.label LIKE 'A%'", schema, 20);
        assertTrue(result.getSql().contains("\"a\".label = \"b\".label"));
        assertTrue(result.getSql().contains("LOWER(\"a\".label) = LOWER('MiXeD')"));
        assertTrue(result.getSql().contains("\"a\".label LIKE 'A%'"));
        assertFalse(result.getWarnings().contains("Text-label comparisons use case-insensitive equality."));
    }

    @Test
    void keepsSubqueryAliasScopesSeparate() {
        var result = validator.validate("SELECT l.label FROM labels l WHERE l.label IN"
                + " (SELECT l.label FROM labels l WHERE l.sample_id = 'AbC')", schema, 20);
        assertFalse(result.getSql().contains("LOWER("));
    }
}
