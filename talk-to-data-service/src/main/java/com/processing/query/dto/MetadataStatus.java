package com.processing.query.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.processing.query.model.QueryDomain;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Status information for cached schema metadata.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MetadataStatus {
    private QueryDomain domain;
    private boolean available;
    private Instant lastUpdated;
    private String error;
}
