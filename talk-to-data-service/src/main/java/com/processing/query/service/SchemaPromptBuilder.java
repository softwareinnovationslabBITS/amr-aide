package com.processing.query.service;

import com.processing.query.dto.SchemaColumn;
import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.dto.SchemaTable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class SchemaPromptBuilder {

    public String buildSchemaDdl(SchemaMetadataResponse schema) {
        if (schema == null || schema.getTables() == null) {
            return "";
        }

        StringBuilder builder = new StringBuilder();
        for (SchemaTable table : schema.getTables()) {
            String tableName = table.getName();
            // Skip PostgreSQL internal partition slices (e.g. isolate_p_2020_2023) to keep prompt focused
            if (tableName != null && tableName.contains("_p_")) {
                continue;
            }

            builder.append("-- Table: ").append(tableName);
            if (table.getType() != null) {
                builder.append(" (").append(table.getType()).append(")");
            }
            builder.append("\n");
            builder.append("CREATE TABLE ").append(tableName).append(" (\n");

            List<SchemaColumn> columns = table.getColumns() == null ? List.of() : table.getColumns();
            List<String> primaryKeys = new ArrayList<>();
            for (SchemaColumn column : columns) {
                builder.append("  ")
                        .append(column.getName())
                        .append(" ")
                        .append(column.getDataType());
                if (!column.isNullable()) {
                    builder.append(" NOT NULL");
                }
                if (column.getSampleValues() != null && !column.getSampleValues().isEmpty()) {
                    builder.append(" -- Values: ").append(column.getSampleValues());
                }
                builder.append(",\n");
                if (column.isPrimaryKey()) {
                    primaryKeys.add(column.getName());
                }
            }
            if (!primaryKeys.isEmpty()) {
                builder.append("  PRIMARY KEY (")
                        .append(primaryKeys.stream().collect(Collectors.joining(", ")))
                        .append(")\n");
            } else if (!columns.isEmpty()) {
                int lastIndex = builder.lastIndexOf(",\n");
                if (lastIndex != -1) {
                    builder.delete(lastIndex, lastIndex + 2);
                    builder.append("\n");
                }
            }

            builder.append(");\n\n");
        }

        if (schema.getRelationships() != null && !schema.getRelationships().isEmpty()) {
            builder.append("### Key Foreign Key Relationships & Table Joins:\n");
            Set<String> seenRel = new java.util.LinkedHashSet<>();
            for (var rel : schema.getRelationships()) {
                String tbl = rel.getTable();
                String refTbl = rel.getReferencedTable();
                if (tbl == null || refTbl == null) continue;
                tbl = tbl.replaceAll("_p_\\d+.*", "");
                refTbl = refTbl.replaceAll("_p_\\d+.*", "");
                String col = rel.getColumn();
                String refCol = rel.getReferencedColumn();
                if (col.contains("year") && !refCol.contains("year")) continue;
                if (col.contains("id") && refCol.contains("year")) continue;
                String line = "-- " + tbl + "." + col + " -> " + refTbl + "." + refCol;
                if (seenRel.add(line)) {
                    builder.append(line).append("\n");
                }
            }
            builder.append("\n");
        }

        builder.append(TtdPrompts.SCHEMA_RULES);
        Set<String> tableNames = schema.getTables().stream().map(SchemaTable::getName).collect(Collectors.toSet());
        if (tableNames.contains("isolate")) {
            builder.append(TtdPrompts.SCHEMA_SURVEILLANCE);
        }
        if (tableNames.contains("fact_amr")) {
            builder.append(TtdPrompts.SCHEMA_CLINICAL);
        }
        builder.append(TtdPrompts.SCHEMA_REPORTING);
        builder.append(TtdPrompts.SCHEMA_FILTERING);

        return builder.toString();
    }
}
