package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for Phenotypes.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Data
@Entity
@Table(name = "phenotype")
public class Phenotype {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long phenotypeId;

    @Column(nullable = false, unique = true, length = 150)
    private String name;
}
