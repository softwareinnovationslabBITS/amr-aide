package com.processing.query.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ttd_turn")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TurnEntity {

    @Id
    private UUID id;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Column(name = "turn_index", nullable = false)
    private Integer turnIndex;

    @Column(name = "question", nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(name = "generated_sql", columnDefinition = "TEXT")
    private String generatedSql;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_columns", columnDefinition = "JSONB")
    private String resultColumns;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_rows", columnDefinition = "JSONB")
    private String resultRows;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "context_info", columnDefinition = "JSONB")
    private String contextInfo;

    @Column(name = "elapsed_ms")
    private Integer elapsedMs;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;
}

