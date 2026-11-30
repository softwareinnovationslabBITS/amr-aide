package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class GroovyWorkerTransformerTest {
    @Test
    void helperMethodsUseWorkerScopedImmutableReferences() throws Exception {
        String script =
                """
                class HelperTransformer extends BaseDataTransformer {
                    private String lookup(Map refs, String key) {
                        return refs.labels[key]
                    }
                    List<Map<String, Object>> transform(Map<String, Object> row, Map<String, Object> refs) {
                        if (row.mutate) refs.labels.put('code', 'changed')
                        return [[label: lookup(refs, 'code'), id: row.id]]
                    }
                }
                """;
        try (var worker = new GroovyWorkerTransformer(script, 5000, () -> {})) {
            var references = Map.<String, Object>of("labels", Map.of("code", "original"));
            assertEquals(
                    "original",
                    worker.transform(Map.of("id", "001"), references).get(0).get("label"));
            assertThrows(
                    RuntimeException.class,
                    () -> worker.transform(Map.of("mutate", true), references));
            var next =
                    worker.transform(
                            Map.of("id", "002"), Map.of("labels", Map.of("code", "replacement")));
            assertEquals(List.of(Map.of("label", "original", "id", "002")), next);
        }
    }
}
