package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for Source.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Data
@Entity
@Table(name = "lu_source")
public class LuSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long sourceId;

    @Column(nullable = false, unique = true, length = 200)
    private String name;
}
