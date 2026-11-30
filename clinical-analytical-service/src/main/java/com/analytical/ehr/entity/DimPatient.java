package com.analytical.ehr.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.OffsetDateTime;

/**
 * Dimension table entity for anonymized patient demographics.
 *
 * @author prithvish
 * @author vishrut.bhushan
 */
@Entity
@Table(name = "dim_patient")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DimPatient {

    @Id
    @Column(name = "patient_id", nullable = false)
    private String patientId;

    @Column(name = "age_group")
    private String ageGroup;

    @Column(name = "age_observed_at")
    private OffsetDateTime ageObservedAt;

    @Column(name = "gender")
    private String gender;
}
