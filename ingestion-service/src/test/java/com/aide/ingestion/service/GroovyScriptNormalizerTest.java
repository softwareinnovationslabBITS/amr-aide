package com.aide.ingestion.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GroovyScriptNormalizerTest {
    @Test
    void preservesPrefixWhenAnExistingListPrecedesARecordReturn() {
        String script = "class Mapper {\n if (skip) {\n return []\n }\n return [year: 2024]\n}";
        assertEquals(script.replace("return [year: 2024]", "return [[year: 2024]]"),
                GroovyScriptNormalizer.normalizeSingleRecordListReturn(script));
    }

    @Test
    void leavesListReturnsUnchanged() {
        String script = "return [[year: 2024]]";
        assertEquals(script, GroovyScriptNormalizer.normalizeSingleRecordListReturn(script));
    }

    @Test
    void preservesNestedValuesAndQuotedBrackets() {
        assertEquals("return [[name: '] quoted', results: [[value: 1]]]]",
                GroovyScriptNormalizer.normalizeSingleRecordListReturn("return [name: '] quoted', results: [[value: 1]]]"));
    }

    @Test
    void rewritesElvisReturnStatementsIntoValidConditionals() {
        String input = """
                def isolateId = findVal(record, ['ID']) ?: return []
                String species = findVal(record, ['Species']) ?: return null
                """;
        String normalized = GroovyScriptNormalizer.normalizeElvisReturns(input);

        assertTrue(normalized.contains("def isolateId = findVal(record, ['ID'])"));
        assertTrue(normalized.contains("if (!isolateId) return []"));
        assertTrue(normalized.contains("String species = findVal(record, ['Species'])"));
        assertTrue(normalized.contains("if (!species) return null"));
        assertFalse(normalized.contains("?: return"));
    }

    @Test
    void normalizeScriptAppliesBothRecordWrappingAndElvisReturns() {
        String input = """
                def id = findVal(record, ['id']) ?: return []
                return [isolateId: id, year: 2024]
                """;
        String normalized = GroovyScriptNormalizer.normalizeScript(input);

        assertTrue(normalized.contains("if (!id) return []"));
        assertTrue(normalized.contains("return [[isolateId: id, year: 2024]]"));
    }

    @Test
    void identifiesMapToListContractErrors() {
        String matchError = "Cannot cast object 'foo' with class 'java.util.LinkedHashMap' to class 'java.util.List'";
        String differentError = "Cannot cast object 'foo' with class 'java.lang.String' to class 'java.lang.Integer'";

        assertTrue(GroovyScriptNormalizer.isMapToListContractError(matchError));
        assertFalse(GroovyScriptNormalizer.isMapToListContractError(differentError));
        assertFalse(GroovyScriptNormalizer.isMapToListContractError(null));
    }
}
