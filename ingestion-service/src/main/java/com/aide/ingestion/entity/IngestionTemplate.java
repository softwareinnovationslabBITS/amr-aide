package com.aide.ingestion.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "ingestion_template")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionTemplate {

    @Id
    @Column(name = "template_id", length = 50)
    private String templateId;

    @Column(name = "domain", nullable = false, length = 20)
    private String domain; // SURVEILLANCE, CLINICAL, GENOMIC

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "fingerprint", nullable = false, length = 128)
    private String fingerprint;

    @Column(name = "transformer_code", columnDefinition = "TEXT")
    private String transformerCode;

    @Column(name = "mapping_plan", columnDefinition = "TEXT")
    private String mappingPlan;

    @Column(name = "usage_count", nullable = false)
    @Builder.Default
    private Integer usageCount = 0;

    @Column(name = "is_approved", nullable = false)
    @Builder.Default
    private Boolean isApproved = true;

    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP")
    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PrePersist
    @PreUpdate
    public void onSave() {
        if (this.updatedAt == null) {
            this.updatedAt = LocalDateTime.now();
        }
        if (this.isApproved == null) {
            this.isApproved = true;
        }
    }
}

