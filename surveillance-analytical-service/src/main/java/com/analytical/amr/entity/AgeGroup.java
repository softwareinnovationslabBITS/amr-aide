package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * Entity class for storing Age Groups.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
@Data
@Entity
@Table(name = "age_group")
public class AgeGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long ageGroupId;

    @Column(nullable = false, unique = true, length = 50)
    private String ageGroup;
}
