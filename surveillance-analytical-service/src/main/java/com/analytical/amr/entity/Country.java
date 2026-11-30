package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.util.List;

/**
 * Entity class for Countries.
 *
 * @author vishrut.bhushan
 * @version 2.0
 */
@Entity
@Table(name = "country")
@Data
public class Country {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long countryId;

    @Column(unique = true, length = 3)
    private String iso3;

    @Column(nullable = false, length = 100)
    private String name;

    @OneToMany(mappedBy = "country", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    @lombok.EqualsAndHashCode.Exclude
    @lombok.ToString.Exclude
    private List<State> states;

    /** Derives the ISO 3166-1 alpha-3 code from the country name before persist or update. */
    @PrePersist
    @PreUpdate
    public void setIso3FromName() {
        if (this.name != null && (this.iso3 == null || this.iso3.isEmpty())) {
            String iso3Code = CountryIso3Map.COUNTRY_TO_ISO3.get(this.name.trim());
            if (iso3Code != null) {
                this.iso3 = iso3Code;
            }
        }
    }
}
