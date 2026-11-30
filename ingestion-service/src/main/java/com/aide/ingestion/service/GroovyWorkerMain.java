package com.aide.ingestion.service;

import com.aide.ingestion.transform.DataTransformer;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Line-oriented process entrypoint; only JSON requests and responses use stdout. */
public final class GroovyWorkerMain {
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private GroovyWorkerMain() {}

    public static void main(String[] args) throws Exception {
        PrintWriter protocol =
                new PrintWriter(new OutputStreamWriter(System.out, StandardCharsets.UTF_8), true);
        System.setOut(new PrintStream(System.err, true, StandardCharsets.UTF_8));
        ObjectMapper mapper = new ObjectMapper();
        BufferedReader input =
                new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        DataTransformer transformer = null;
        try {
            Map<String, Object> init = mapper.readValue(input.readLine(), MAP_TYPE);
            transformer = new GroovySandboxRunner().compile(String.valueOf(init.get("script")));
            protocol.println(mapper.writeValueAsString(Map.of("ready", true)));
        } catch (Throwable exception) {
            protocol.println(
                    mapper.writeValueAsString(
                            Map.of("ready", false, "error", safeMessage(exception))));
            return;
        }
        try (DataTransformer closeableTransformer = transformer) {
            Map<String, Object> referenceMaps = Collections.emptyMap();
            String line;
            while ((line = input.readLine()) != null) {
                try {
                    Map<String, Object> request = mapper.readValue(line, MAP_TYPE);
                    if (request.containsKey("referenceMaps")) {
                        referenceMaps =
                                freezeMap(
                                        mapper.convertValue(
                                                request.get("referenceMaps"), MAP_TYPE));
                        protocol.println(
                                mapper.writeValueAsString(Map.of("referencesReady", true)));
                        continue;
                    }
                    Map<String, Object> record = castMap(request.get("record"));
                    List<Map<String, Object>> rows =
                            closeableTransformer.transform(record, referenceMaps);
                    protocol.println(
                            mapper.writeValueAsString(
                                    Map.of("rows", rows == null ? List.of() : rows)));
                } catch (Throwable exception) {
                    protocol.println(
                            mapper.writeValueAsString(Map.of("error", safeMessage(exception))));
                }
            }
        }
    }

    private static Map<String, Object> freezeMap(Map<String, Object> source) {
        Map<String, Object> copy = new java.util.LinkedHashMap<>();
        source.forEach((key, value) -> copy.put(key, freeze(value)));
        return Collections.unmodifiableMap(copy);
    }

    private static Object freeze(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new java.util.LinkedHashMap<>();
            map.forEach((key, item) -> copy.put(key.toString(), freeze(item)));
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof List<?> list)
            return list.stream().map(GroovyWorkerMain::freeze).toList();
        return value;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object value) {
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : Collections.emptyMap();
    }

    private static String safeMessage(Throwable exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank()
                ? exception.getClass().getSimpleName()
                : message;
    }
}
