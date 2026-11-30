package com.processing.query.service;

import com.processing.query.dto.SchemaColumn;
import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.dto.SchemaTable;
import com.processing.query.dto.SqlValidationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SqlValidatorTest {

    private SqlValidator validator;
    private SchemaMetadataResponse mockSchema;

    @BeforeEach
    void setUp() {
        validator = new SqlValidator();

        SchemaColumn colIsoId = SchemaColumn.builder().name("isolate_id").dataType("integer").build();
        SchemaColumn colSpecies = SchemaColumn.builder().name("species").dataType("varchar").build();
        SchemaColumn colYear = SchemaColumn.builder().name("year").dataType("integer").build();
        SchemaColumn colGender = SchemaColumn.builder().name("gender").dataType("varchar").build();
        SchemaColumn colActive = SchemaColumn.builder().name("is_active").dataType("boolean").build();

        SchemaTable isolateTable = SchemaTable.builder()
                .name("isolate")
                .type("table")
                .columns(List.of(colIsoId, colSpecies, colYear, colGender, colActive))
                .build();

        SchemaColumn colResId = SchemaColumn.builder().name("result_id").dataType("integer").build();
        SchemaColumn colDrug = SchemaColumn.builder().name("drug_name").dataType("varchar").build();
        SchemaColumn colInterp = SchemaColumn.builder().name("interpretation").dataType("varchar").build();
        SchemaColumn colMic = SchemaColumn.builder().name("mic_value").dataType("numeric").build();

        SchemaTable resultTable = SchemaTable.builder()
                .name("antibiotic_result")
                .type("table")
                .columns(List.of(colResId, colDrug, colInterp, colMic))
                .build();

        mockSchema = SchemaMetadataResponse.builder()
                .domain("surveillance")
                .tables(List.of(isolateTable, resultTable))
                .build();
    }

    @Test
    @DisplayName("Empty or null SQL throws IllegalArgumentException")
    void testEmptySqlThrowsException() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate("", mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("   ", mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(null, mockSchema, 100));
    }

    @Test
    @DisplayName("DDL and DML mutations are strictly rejected")
    void testDisallowedStatementsRejected() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate("DROP TABLE isolate", mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("DELETE FROM isolate WHERE year < 2015", mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("UPDATE isolate SET year = 2020", mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("INSERT INTO isolate (species) VALUES ('E. coli')", mockSchema, 100));
    }

    @Test
    @DisplayName("SELECT * is rejected to prevent table dumping and ensure explicit column projections")
    void testSelectStarRejected() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate("SELECT * FROM isolate", mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("SELECT i.* FROM isolate i", mockSchema, 100));
    }

    @Test
    @DisplayName("Unwhitelisted tables or schema breaches are rejected")
    void testUnauthorizedTableRejected() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate("SELECT username, password_hash FROM users", mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("SELECT table_name FROM pg_catalog.pg_tables", mockSchema, 100));
    }

    @Test
    @DisplayName("Unwhitelisted columns are rejected")
    void testUnauthorizedColumnRejected() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate("SELECT credit_card FROM isolate", mockSchema, 100));
    }

    @Test
    @DisplayName("Valid SELECT query is accepted and auto-appends LIMIT when missing")
    void testValidSelectWithAutoLimit() {
        String sql = "SELECT species, year FROM isolate WHERE year >= 2018";
        SqlValidationResult result = validator.validate(sql, mockSchema, 50);

        assertNotNull(result);
        assertNotNull(result.getSql());
        assertTrue(result.getSql().toUpperCase().contains("LIMIT 50"));
    }

    @Test
    @DisplayName("Active datasets are enforced in the validated SQL")
    void testActiveDatasetVisibilityIsInjected() {
        SqlValidationResult result = validator.validate(
                "SELECT i.species, i.year FROM isolate i", mockSchema, 100);
        assertTrue(result.getSql().toLowerCase().contains("\"i\".is_active is true"), result.getSql());
    }

    @Test
    @DisplayName("RIGHT and FULL joins are rejected when they could bypass active filtering")
    void testUnsafeOuterJoinRejected() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "SELECT i.species, r.drug_name FROM isolate i RIGHT JOIN antibiotic_result r ON i.isolate_id = r.result_id",
                mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "SELECT i.species, r.drug_name FROM isolate i FULL JOIN antibiotic_result r ON i.isolate_id = r.result_id",
                mockSchema, 100));
    }

    @Test
    @DisplayName("Unsafe PostgreSQL functions are rejected")
    void testUnsafeFunctionRejected() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "SELECT species, pg_sleep(5) FROM isolate", mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "SELECT species, pg_catalog.pg_read_binary_file('/etc/passwd') FROM isolate", mockSchema, 100));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "SELECT species, \"pg_catalog\".\"pg_read_binary_file\"('/etc/passwd') FROM isolate", mockSchema, 100));
    }

    @Test
    @DisplayName("Requested limits above the configured maximum are clamped")
    void testExistingLimitIsClamped() {
        SqlValidationResult result = validator.validate(
                "SELECT species, year FROM isolate LIMIT 10000", mockSchema, 50);
        assertTrue(result.getSql().toUpperCase().contains("LIMIT 50"), result.getSql());
    }

    @Test
    @DisplayName("Result limits preserve explicitly requested subquery inputs")
    void testSubqueryInputsAndMutatingFunctions() {
        SqlValidationResult result = validator.validate(
                "SELECT species FROM isolate WHERE isolate_id IN (SELECT result_id FROM antibiotic_result LIMIT 1000)", mockSchema, 50);
        assertTrue(result.getSql().toUpperCase().contains("LIMIT 50"), result.getSql());
        assertTrue(result.getSql().toUpperCase().contains("LIMIT 1000"), result.getSql());
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "SELECT nextval('some_sequence') FROM isolate", mockSchema, 50));
    }

    @Test
    void aggregateSubqueryInputIsNotSilentlySampled() {
        SqlValidationResult result = validator.validate(
                "SELECT COUNT(*) FROM (SELECT DISTINCT species FROM isolate) cultures", mockSchema, 50);
        String sql = result.getSql().toUpperCase();
        assertEquals(1, sql.split("LIMIT", -1).length - 1, sql);
        assertTrue(sql.endsWith("LIMIT 50"), sql);
        assertTrue(sql.contains("IS_ACTIVE IS TRUE"), sql);
    }

    @Test
    void cteAggregateInputIsNotSilentlySampled() {
        SqlValidationResult result = validator.validate(
                "WITH cultures AS (SELECT DISTINCT species FROM isolate) SELECT COUNT(*) FROM cultures", mockSchema, 50);
        String sql = result.getSql().toUpperCase();
        assertEquals(1, sql.split("LIMIT", -1).length - 1, sql);
        assertTrue(sql.endsWith("LIMIT 50"), sql);
    }

    @Test
    @DisplayName("Markdown fences, SQL comments, and outer quotes are cleanly sanitized")
    void testSanitizationOfFencesAndComments() {
        String rawPromptOutput = "```sql\n-- Retrieve isolates\nSELECT species, gender FROM isolate /* filter */ WHERE year = 2020;\n```";
        SqlValidationResult result = validator.validate(rawPromptOutput, mockSchema, 100);

        assertNotNull(result);
        assertNotNull(result.getSql());
        assertFalse(result.getSql().contains("```"));
        assertFalse(result.getSql().contains("--"));
        assertFalse(result.getSql().contains("/* filter */"));
    }

    @Test
    @DisplayName("Window aggregates validate and retain active dataset filtering")
    void testWindowAggregateValidation() {
        SqlValidationResult result = validator.validate(
                "SELECT i.species, SUM(COUNT(i.isolate_id)) OVER () AS total_count "
                        + "FROM isolate i GROUP BY i.species ORDER BY i.species LIMIT 20",
                mockSchema, 50);
        assertTrue(result.getSql().toLowerCase().contains("is_active is true"), result.getSql());
        assertTrue(result.getSql().toUpperCase().contains("OVER ()"), result.getSql());
    }
    @Test
    void countWithMultipleArgumentsReturnsActionablePostgresGuidance() {
        var error = assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "SELECT COUNT(DISTINCT isolate_id, year) FROM isolate", mockSchema, 100));
        assertTrue(error.getMessage().contains("COUNT(DISTINCT (col1, col2))"));
        assertDoesNotThrow(() -> validator.validate(
                "SELECT COUNT(DISTINCT (isolate_id, year)) FROM isolate", mockSchema, 100));
    }

    @Test
    void validatesCteProjectionNamesAndTheirInputColumns() {
        var result = validator.validate("WITH yearly AS (SELECT year, COUNT(*) AS total_tests FROM isolate GROUP BY year) "
                + "SELECT y.year, y.total_tests FROM yearly y ORDER BY y.year", mockSchema, 50);
        assertTrue(result.getSql().contains("total_tests"));
        assertTrue(result.getSql().contains("is_active IS TRUE"));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "WITH yearly AS (SELECT nonexistent AS total_tests FROM isolate) SELECT total_tests FROM yearly", mockSchema, 50));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(
                "WITH yearly AS (SELECT year FROM isolate) SELECT y.nonexistent FROM yearly y", mockSchema, 50));
    }

    @Test
    void validatesDerivedTableProjectionNames() {
        assertDoesNotThrow(() -> validator.validate(
                "SELECT totals.year, totals.total_tests FROM (SELECT year, COUNT(*) AS total_tests FROM isolate GROUP BY year) totals", mockSchema, 50));
    }

    @Test
    void quotesAliasesAndReferencesWithoutChangingPostgresCaseFolding() {
        var result = validator.validate("SELECT DO.species FROM isolate DO WHERE DO.year = 2020", mockSchema, 50);
        assertTrue(result.getSql().contains("isolate \"do\""));
        assertTrue(result.getSql().contains("\"do\".species"));
        assertTrue(result.getSql().contains("\"do\".is_active"));
        assertDoesNotThrow(() -> validator.validate(result.getSql(), mockSchema, 50));
    }

    @Test
    void rejectsCultureCountsThatMergeCulturesOrSplitThemByOrganism() {
        var table = SchemaTable.builder().name("fact_amr").columns(
                List.of("job_id", "patient_id", "culture_order_id", "organism_id", "antibiotic_id")
                        .stream().map(name -> SchemaColumn.builder().name(name).dataType("integer").build())
                        .toList()).build();
        var clinical = SchemaMetadataResponse.builder().tables(List.of(table)).build();
        String query = "SELECT COUNT(*) FROM (SELECT culture_order_id FROM fact_amr GROUP BY %s "
                + "HAVING COUNT(DISTINCT antibiotic_id) >= 2) cultures";
        String key = "job_id, patient_id, culture_order_id";
        for (String invalid : List.of("culture_order_id", key + ", organism_id")) {
            var error = assertThrows(IllegalArgumentException.class,
                    () -> validator.validate(query.formatted(invalid), clinical, 100));
            assertTrue(error.getMessage().contains("Qualify cultures"));
        }
        assertDoesNotThrow(() -> validator.validate(query.formatted(key), clinical, 100));
    }
    @Test
    void bothDrugCountRequiresPerCultureQualification() {
        var table = SchemaTable.builder().name("fact_amr").columns(
                List.of("job_id", "patient_id", "culture_order_id", "antibiotic_id")
                        .stream().map(name -> SchemaColumn.builder().name(name).dataType("integer").build())
                        .toList()).build();
        var clinical = SchemaMetadataResponse.builder().tables(List.of(table)).build();
        var either = "SELECT COUNT(*) FROM (SELECT DISTINCT culture_order_id FROM fact_amr "
                + "WHERE antibiotic_id IN (1, 2)) cultures";
        var both = "SELECT COUNT(*) FROM (SELECT culture_order_id FROM fact_amr "
                + "WHERE antibiotic_id IN (1, 2) GROUP BY job_id, patient_id, culture_order_id "
                + "HAVING COUNT(DISTINCT antibiotic_id) = 2) cultures";
        assertThrows(IllegalArgumentException.class, () -> validator.validate(either, clinical, 100, true));
        assertDoesNotThrow(() -> validator.validate(both, clinical, 100, true));
    }
}
