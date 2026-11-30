package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for Genes.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Data
@Entity
@Table(name = "gene")
public class Gene {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long geneId;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(length = 150)
    private String family;
}
