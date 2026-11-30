package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;

import com.aide.ingestion.transform.DataTransformer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

class GroovySandboxRunnerTest {

    private GroovySandboxRunner sandboxRunner;

    @BeforeEach
    void setUp() {
        sandboxRunner = new GroovySandboxRunner();
    }

    @Test
    void defaultsToProcessIsolationAndRejectsUnknownModes() throws Exception {
        String script =
                """
                class ExampleTransformer extends BaseDataTransformer {
                    List<Map<String, Object>> transform(Map<String, Object> row, Map<String, Object> refs) {
                        return [[value: row.value]]
                    }
                }
                """;
        try (var transformer = sandboxRunner.compileAuto(script)) {
            assertInstanceOf(GroovyWorkerTransformer.class, transformer);
            assertEquals(
                    List.of(Map.of("value", "preserved")),
                    transformer.transform(Map.of("value", "preserved"), Map.of()));
        }
        org.springframework.test.util.ReflectionTestUtils.setField(
                sandboxRunner, "executionMode", "invalid");
        assertThrows(IllegalArgumentException.class, () -> sandboxRunner.compileAuto(script));
    }

    @Test
    @DisplayName("Empty or null script throws IllegalArgumentException")
    void testEmptyScriptThrowsException() {
        assertThrows(IllegalArgumentException.class, () -> sandboxRunner.compile(""));
        assertThrows(IllegalArgumentException.class, () -> sandboxRunner.compile("   "));
        assertThrows(IllegalArgumentException.class, () -> sandboxRunner.compile(null));
    }

    @Test
    @DisplayName("Malicious scripts attempting System.exit are blocked by SecurityException")
    void testSystemExitBlocked() {
        String script =
                "class MaliciousTransformer extends BaseDataTransformer { List<Map<String, Object>>"
                    + " transform(Map<String, Object> r, Map<String, Object> ref) { System.exit(0);"
                    + " return []; } }";
        assertThrows(SecurityException.class, () -> sandboxRunner.compile(script));
    }

    @Test
    @DisplayName("Malicious scripts attempting ProcessBuilder or Runtime execution are blocked")
    void testProcessExecutionBlocked() {
        String script1 =
                "class MaliciousTransformer extends BaseDataTransformer { List<Map<String, Object>>"
                        + " transform(Map<String, Object> r, Map<String, Object> ref) { new"
                        + " ProcessBuilder('ls').start(); return []; } }";
        assertThrows(SecurityException.class, () -> sandboxRunner.compile(script1));

        String script2 =
                "class MaliciousTransformer extends BaseDataTransformer { List<Map<String, Object>>"
                        + " transform(Map<String, Object> r, Map<String, Object> ref) {"
                        + " Runtime.getRuntime().exec('id'); return []; } }";
        assertThrows(SecurityException.class, () -> sandboxRunner.compile(script2));
    }

    @Test
    @DisplayName("Malicious scripts attempting reflection or classloaders are blocked")
    void testReflectionBlocked() {
        String script =
                "class MaliciousTransformer extends BaseDataTransformer { List<Map<String, Object>>"
                        + " transform(Map<String, Object> r, Map<String, Object> ref) {"
                        + " this.getClass().getClassLoader(); return []; } }";
        assertThrows(SecurityException.class, () -> sandboxRunner.compile(script));
    }

    @Test
    @DisplayName("Valid Groovy transformer compiles and executes successfully")
    void testValidTransformerExecution() throws Exception {
        String script =
                """
            class SampleTransformer extends BaseDataTransformer {
                List<Map<String, Object>> transform(Map<String, Object> record, Map<String, Object> ref) {
                    Map<String, Object> row = new LinkedHashMap<>()
                    row.put("isolate_id", findVal(record, ["ID", "Isolate ID"]))
                    row.put("species", findVal(record, ["Species"]))
                    row.put("gender", parseGender(findVal(record, ["Gender"])))
                    return Collections.singletonList(row)
                }
            }
            """;

        DataTransformer transformer = sandboxRunner.compile(script);
        assertNotNull(transformer);

        Map<String, Object> record = new HashMap<>();
        record.put("Isolate ID", "ISO-999");
        record.put("Species", "Klebsiella pneumoniae");
        record.put("Gender", "Female");

        List<Map<String, Object>> results = transformer.transform(record, Collections.emptyMap());
        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals("ISO-999", results.get(0).get("isolate_id"));
        assertEquals("Klebsiella pneumoniae", results.get(0).get("species"));
        assertEquals("FEMALE", results.get(0).get("gender"));
    }

    @Test
    @DisplayName("Groovy local values used after try blocks are declared in the enclosing scope")
    void testValueAssignedInsideTryIsAvailableInReturnedRecord() throws Exception {
        String script =
                """
            class ScopedTransformer extends BaseDataTransformer {
                List<Map<String, Object>> transform(Map<String, Object> record, Map<String, Object> refs) {
                    def isolateIdSource = findVal(record, ["Isolate Id"])
                    def isolateId = null
                    try {
                        isolateId = parseInteger(isolateIdSource?.toString())
                    } catch (Exception ignored) {
                        return []
                    }
                    if (isolateId == null) return []
                    return [[isolateId: isolateId]]
                }
            }
            """;
        try (DataTransformer transformer = sandboxRunner.compile(script)) {
            List<Map<String, Object>> output =
                    transformer.transform(Map.of("Isolate Id", "42"), Collections.emptyMap());
            assertEquals(42, output.get(0).get("isolateId"));
        }
    }

    @Test
    @DisplayName("A single map returned by an AI transformer is normalized to the list contract")
    void testSingleMapReturnIsWrappedWithoutChangingNestedData() throws Exception {
        String script =
                """
            class MapReturnTransformer extends BaseDataTransformer {
                List<Map<String, Object>> transform(Map<String, Object> record, Map<String, Object> refs) {
                    return [
                        isolateId: record.get("id"),
                        note: "value with [brackets] and: punctuation",
                        results: [[antibiotic: "Drug", mic: 1]]
                    ]
                }
            }
            """;
        String normalized = GroovyScriptNormalizer.normalizeSingleRecordListReturn(script);
        assertNotEquals(script, normalized);
        try (DataTransformer transformer = sandboxRunner.compile(normalized)) {
            List<Map<String, Object>> output =
                    transformer.transform(Map.of("id", "ISO-1"), Collections.emptyMap());
            assertEquals(1, output.size());
            assertEquals("ISO-1", output.get(0).get("isolateId"));
            assertEquals("value with [brackets] and: punctuation", output.get(0).get("note"));
            assertEquals(
                    "Drug",
                    ((Map<?, ?>) ((List<?>) output.get(0).get("results")).get(0))
                            .get("antibiotic"));
        }
    }

    @Test
    @DisplayName("Valid list returns remain unchanged by singleton-map normalization")
    void testExistingListReturnIsUnchanged() {
        String script =
                "class ValidTransformer extends BaseDataTransformer { List<Map<String,Object>>"
                        + " transform(Map<String,Object> r, Map<String,Object> refs) { return [[id:"
                        + " r.get('id')]] } }";
        assertEquals(script, GroovyScriptNormalizer.normalizeSingleRecordListReturn(script));
    }

    @Test
    @DisplayName("Approved Groovy transformations execute in a separate worker process")
    void testIsolatedWorkerExecution() throws Exception {
        String script =
                "class WorkerTransformer extends BaseDataTransformer { List<Map<String,Object>>"
                        + " transform(Map<String,Object> record, Map<String,Object> refs) { return"
                        + " [[value: record.get('value')]] } }";
        try (DataTransformer transformer = sandboxRunner.compileIsolated(script)) {
            List<Map<String, Object>> output =
                    transformer.transform(Map.of("value", "isolated"), Collections.emptyMap());
            assertEquals("isolated", output.get(0).get("value"));
        }
    }
}
