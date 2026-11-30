package com.analytical.ehr.service;

import org.springframework.core.io.ClassPathResource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class ClinicalFactSql {
    static final String UPSERT = load();
    private ClinicalFactSql() { }

    private static String load() {
        try (var input = new ClassPathResource("sql/clinical-fact-upsert.sql").getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Clinical persistence query is unavailable", exception);
        }
    }
}
