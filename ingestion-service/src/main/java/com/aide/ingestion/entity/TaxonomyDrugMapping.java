package com.aide.ingestion.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "taxonomy_drug_mapping")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaxonomyDrugMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "alias_name", nullable = false, unique = true, length = 150)
    private String aliasName;

    @Column(name = "canonical_name", nullable = false, length = 150)
    private String canonicalName;

    @Column(name = "drug_class", nullable = false, length = 150)
    private String drugClass;

    @Column(name = "aware_category", nullable = false, length = 50)
    private String awareCategory; // Access, Watch, Reserve

    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP")
    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PrePersist
    @PreUpdate
    public void onSave() {
        if (this.updatedAt == null) {
            this.updatedAt = LocalDateTime.now();
        }
        if (this.aliasName != null) {
            this.aliasName = this.aliasName.trim().toLowerCase();
        }
    }
}

