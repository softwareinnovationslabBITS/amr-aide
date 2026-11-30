package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for storing Isolate x Gene relationships.
 *
 * @author vishrut.bhushan
 * @version 2.0
 */
@Data
@Entity
@Table(name = "isolate_gene")
public class IsolateGene {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "isolate_id", referencedColumnName = "isolateId", nullable = false)
    private Isolate isolate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "gene_id", nullable = false)
    private Gene gene;

    @Column(name = "year", nullable = false)
    private Integer year;

    private Boolean detected = true;

    @Column(length = 255)
    private String variant;
}
