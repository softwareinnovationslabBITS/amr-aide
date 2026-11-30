package com.processing.query.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Column metadata for schema discovery.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SchemaColumn {
    private String name;
    private String dataType;
    private boolean nullable;
    private boolean primaryKey;
    private java.util.List<String> sampleValues;
}
