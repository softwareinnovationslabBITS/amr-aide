package com.aide.ingestion.service;

import java.util.*;

/** Covers populated nested fields without changing runtime records or list contents. */
final class PromptSampleSelector {
    private PromptSampleSelector() {}

    static List<Map<String, Object>> select(List<Map<String, Object>> rows, int limit) {
        if (rows == null || limit < 1) return List.of();
        List<Map<String, Object>> remaining =
                new ArrayList<>(rows.stream().filter(Objects::nonNull).toList());
        List<Map<String, Object>> result = new ArrayList<>();
        Set<String> covered = new HashSet<>();
        while (!remaining.isEmpty() && result.size() < limit) {
            var selected =
                    remaining.stream()
                            .max(
                                    Comparator.comparingLong(
                                            row ->
                                                    paths(row).stream()
                                                            .filter(path -> !covered.contains(path))
                                                            .count()))
                            .orElseThrow();
            result.add(selected);
            covered.addAll(paths(selected));
            remaining.remove(selected);
        }
        return result;
    }

    static Set<String> paths(Map<String, Object> row) {
        Set<String> fields = new TreeSet<>();
        inspect(row, "", fields);
        return fields;
    }

    static Map<String, Object> structure(Map<String, Object> row) {
        if (row.values().stream()
                .noneMatch(value -> value instanceof Map<?, ?> || value instanceof List<?>))
            return Map.of();
        return Map.of(
                "fullFieldPaths",
                paths(row),
                "listExamplesOnly",
                true,
                "runtimeListsAreComplete",
                true);
    }

    private static void inspect(Object value, String path, Set<String> fields) {
        if (value instanceof Map<?, ?> map)
            map.forEach(
                    (key, child) ->
                            inspect(
                                    child,
                                    path.isEmpty() ? key.toString() : path + "." + key,
                                    fields));
        else if (value instanceof List<?> list)
            list.forEach(child -> inspect(child, path + "[]", fields));
        else if (value != null && !value.toString().isBlank()) fields.add(path);
    }
}
