package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for storing Antibiotic Test Results for Isolates.
 *
 * @author vishrut.bhushan
 * @version 2.0
 */
@Data
@Entity
@Table(name = "antibiotic_result")
public class AntibioticResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "isolate_id", referencedColumnName = "isolateId", nullable = false)
    private Isolate isolate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "drug_id", nullable = false)
    private Drug drug;

    @Column(name = "year", nullable = false)
    private Integer year;

    @Column(length = 20)
    @Enumerated(EnumType.STRING)
    private Interpretation interpretation;

    @Column(length = 255)
    private String micText;

    private Double micValue;

    public enum Interpretation {
        SUSCEPTIBLE, INTERMEDIATE, RESISTANT
    }
}
