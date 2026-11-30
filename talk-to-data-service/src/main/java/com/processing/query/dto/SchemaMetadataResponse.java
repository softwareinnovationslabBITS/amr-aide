package com.processing.query.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Schema metadata response payload.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SchemaMetadataResponse {
    private String domain;
    private String schemaName;
    private List<SchemaTable> tables;
    private List<SchemaRelationship> relationships;
    private SchemaExtras extras;
}
