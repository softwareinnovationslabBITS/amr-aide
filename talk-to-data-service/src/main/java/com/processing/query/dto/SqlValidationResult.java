package com.processing.query.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * SQL validation outcome.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SqlValidationResult {
    private String sql;
    private List<String> warnings;
}
