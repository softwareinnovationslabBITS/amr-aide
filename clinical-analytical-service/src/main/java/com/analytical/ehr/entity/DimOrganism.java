package com.analytical.ehr.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Dimension table entity for organism taxonomy names used in fact rows.
 *
 * @author prithvish
 * @author vishrut.bhushan
 */
@Entity
@SequenceGenerator(name = "dim_organism_seq", sequenceName = "dim_organism_organism_id_seq", allocationSize = 1)
@Table(name = "dim_organism")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DimOrganism {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "dim_organism_seq")
    @Column(name = "organism_id")
    private Integer organismId;

    @Column(name = "organism_name", nullable = false, unique = true)
    private String organismName;

    @Column(name = "species", nullable = false)
    private String species;

    @Column(name = "genus", nullable = false)
    private String genus;

    @Column(name = "family", nullable = false)
    private String family;
}
