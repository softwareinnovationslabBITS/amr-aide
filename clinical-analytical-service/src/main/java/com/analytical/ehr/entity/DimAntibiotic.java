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
 * Dimension table entity for canonical antibiotic names and optional class labels.
 *
 * @author prithvish
 * @author vishrut.bhushan
 */
@Entity
@SequenceGenerator(name = "dim_antibiotic_seq", sequenceName = "dim_antibiotic_antibiotic_id_seq", allocationSize = 1)
@Table(name = "dim_antibiotic")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DimAntibiotic {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "dim_antibiotic_seq")
    @Column(name = "antibiotic_id")
    private Integer antibioticId;

    @Column(name = "antibiotic_name", nullable = false, unique = true)
    private String antibioticName;

    @Column(name = "antibiotic_class")
    private String antibioticClass;

    @Column(name = "aware_classification")
    private String awareClassification;
}
