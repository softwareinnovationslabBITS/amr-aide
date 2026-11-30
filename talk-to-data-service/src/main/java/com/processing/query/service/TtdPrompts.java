package com.processing.query.service;

import org.springframework.core.io.ClassPathResource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class TtdPrompts {
    static final String SQL_GENERATION = read("sql-generation.txt");
    static final String SQL_REPAIR = read("sql-repair.txt");
    static final String SUMMARY = read("summary.txt");
    static final String GUARDRAIL = read("guardrail.txt");
    static final String GUARDRAIL_OUTPUT = read("guardrail-output.txt");
    static final String PREPARATION_TASK = read("preparation-task.txt");
    static final String PREPARATION_ACTIONS = read("preparation-actions.txt");

    static final String SCHEMA_SURVEILLANCE = read("schema-surveillance.txt");
    static final String SCHEMA_CLINICAL = read("schema-clinical.txt");
    static final String SCHEMA_REPORTING = read("schema-reporting.txt");
    static final String SCHEMA_RULES = read("schema-rules.txt");
    static final String SCHEMA_FILTERING = read("schema-filtering.txt");

    static final String FOLLOWUP_GENERATION = read("followup-generation.txt");
    static final String FOLLOWUP_PREPARATION = read("followup-preparation.txt");
    static final String TOOL_GUIDANCE = read("tool-observation-guidance.txt");

    private TtdPrompts() { }

    private static String read(String name) {
        try (var input = new ClassPathResource("prompts/" + name).getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("TTD prompt unavailable: " + name, exception);
        }
    }
}
