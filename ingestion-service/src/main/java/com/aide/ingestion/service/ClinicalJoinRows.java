package com.aide.ingestion.service;

import com.aide.ingestion.dto.MappingJoinDto;
import com.aide.ingestion.reader.ClinicalTemporalJoiner;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.*;

final class ClinicalJoinRows {
    private ClinicalJoinRows() {}

    static Object resolve(
            MappingJoinDto join,
            Map<String, String> parent,
            List<Map<String, String>> rows,
            ObjectMapper mapper) {
        if (join.getTemporal() != null) {
            var selected =
                    ClinicalTemporalJoiner.resolve(
                            join.getRelation(), parent, rows, join.getTemporal());
            return selected == null ? Map.of() : selected;
        }
        if (join.getCardinality() == MappingJoinDto.Cardinality.MANY) return rows;
        try {
            List<String> payloads = new ArrayList<>();
            for (var row : rows) payloads.add(mapper.writeValueAsString(row));
            return ClinicalJoinIndexService.resolveUniqueRows(
                    join.getRelation(), payloads.stream().distinct().toList(), mapper);
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            throw new IllegalArgumentException("Cannot inspect related CSV rows", exception);
        }
    }
}
