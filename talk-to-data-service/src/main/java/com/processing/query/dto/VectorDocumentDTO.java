package com.processing.query.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO representing a vector document or individual chunk in Qdrant.
 *
 * @author vishrut.bhushan
 * @version 2.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VectorDocumentDTO {
    private String id;
    private String documentId;
    private String title;
    private String text;
    private Integer chunkIndex;
    private Integer totalChunks;
    private String fullDocument;
    private String createdAt;
    private Double score;
    private List<String> pointIds;
    private String question;
    private String sql;
    private String domain;
    private String summary;
    private String previousQuestion;
    private String previousSql;
    private Boolean isExemplar;
}
