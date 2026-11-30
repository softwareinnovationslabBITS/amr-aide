package com.aide.ingestion.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "taxonomy_pathogen_mapping")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaxonomyPathogenMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "alias_species", nullable = false, unique = true, length = 150)
    private String aliasSpecies;

    @Column(name = "canonical_species", nullable = false, length = 150)
    private String canonicalSpecies;

    @Column(name = "genus", length = 100)
    private String genus;

    @Column(name = "family", length = 100)
    private String family;

    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP")
    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PrePersist
    @PreUpdate
    public void onSave() {
        if (this.updatedAt == null) {
            this.updatedAt = LocalDateTime.now();
        }
        if (this.aliasSpecies != null) {
            this.aliasSpecies = this.aliasSpecies.trim().toLowerCase();
        }
        if (this.genus == null || this.genus.isBlank()) {
            if (this.canonicalSpecies != null && this.canonicalSpecies.contains(" ")) {
                this.genus = this.canonicalSpecies.trim().split(" ")[0];
            } else {
                this.genus = "Unknown";
            }
        }
        if (this.family == null || this.family.isBlank()) {
            this.family = "Unknown";
        }
    }
}

