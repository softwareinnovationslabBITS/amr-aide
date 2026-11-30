package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for State table for a country.
 *
 * @author vishrut.bhushan
 * @version 2.0
 */
@Data
@Entity
@Table(name = "state")
public class State {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long stateId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "country_id", nullable = false)
    @lombok.EqualsAndHashCode.Exclude
    @lombok.ToString.Exclude
    private Country country;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 10)
    private String code;

    /** Normalizes the state name and derives the postal code before persist or update. */
    @PrePersist
    @PreUpdate
    public void normalizeState() {
        if (this.name != null) {
            // Normalize name first (e.g. "Washington DC" → "District of Columbia")
            String normalized = StateNameMap.STATE_NAME_MAP.get(this.name);
            if (normalized != null) {
                this.name = normalized;
            }
            // Derive 2-letter postal code from (possibly normalized) name
            if (this.code == null) {
                String derivedCode = StateCodeMap.STATE_TO_CODE.get(this.name);
                if (derivedCode != null) {
                    this.code = derivedCode;
                }
            }
        }
    }
}
