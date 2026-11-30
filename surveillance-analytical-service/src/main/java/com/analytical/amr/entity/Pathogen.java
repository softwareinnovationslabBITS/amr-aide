package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for Pathogens.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Data
@Entity
@Table(name = "pathogen")
public class Pathogen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long pathogenId;

    @Column(nullable = false, length = 150)
    private String species;

    @Column(length = 100)
    private String genus;

    @Column(length = 100)
    private String family;
}
