package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for storing Drugs.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Data
@Entity
@Table(name = "drug")
public class Drug {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long drugId;

    @Column(nullable = false, unique = true, length = 150)
    private String name;

    @Column(length = 150)
    private String drugClass;

    @Column(length = 30)
    private String awareCategory;
}
