package com.processing.query.dto;

import com.processing.query.model.QueryDomain;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for NL2SQL queries.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QueryRequest {
    private QueryDomain domain;
    private String question;
    private String previousQuestion;
    private String previousSql;
    private Integer maxRows;
    private String conversationId;
}
