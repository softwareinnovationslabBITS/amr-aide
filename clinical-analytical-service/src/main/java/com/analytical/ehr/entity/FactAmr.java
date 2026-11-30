package com.analytical.ehr.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Fact entity at grain (job, culture order, organism, antibiotic).
 *
 * @author prithvish
 * @author vishrut.bhushan
 */
@Entity
@SequenceGenerator(name = "fact_amr_seq", sequenceName = "fact_amr_fact_id_seq", allocationSize = 1)
@Table(
        name = "fact_amr",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_fact_amr_job_patient_culture_org_abx",
                columnNames = {"job_id", "patient_id", "culture_order_id", "organism_id", "antibiotic_id"}
        )
)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FactAmr {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "fact_amr_seq")
    @Column(name = "fact_id")
    private Long factId;

    @Column(name = "job_id", nullable = false)
    private String jobId;

    @Column(name = "site", nullable = false)
    private String site;

    @Column(name = "culture_order_id", nullable = false)
    private String cultureOrderId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private DimPatient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organism_id", nullable = false)
    private DimOrganism organism;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "antibiotic_id", nullable = false)
    private DimAntibiotic antibiotic;

    @Column(name = "culture_description")
    private String cultureDescription;

    @Enumerated(EnumType.STRING)
    @Column(name = "ward")
    private WardType ward;

    @Enumerated(EnumType.STRING)
    @Column(name = "susceptibility")
    private SusceptibilityType susceptibility;

    @Column(name = "result_observed_at")
    private OffsetDateTime resultObservedAt;

    @Column(name = "result_is_preliminary")
    private Boolean resultIsPreliminary;

    @Column(name = "result_conflict", nullable = false)
    private Boolean resultConflict;

    @Column(name = "resistant_time_to_culture")
    private Integer resistantTimeToCulture;

    @Column(name = "had_same_class_exposure", nullable = false)
    private Boolean hadSameClassExposure;

    @Column(name = "min_days_same_class")
    private Integer minDaysSameClass;

    @Column(name = "had_diff_class_exposure", nullable = false)
    private Boolean hadDiffClassExposure;

    @Column(name = "min_days_diff_class")
    private Integer minDaysDiffClass;

    @Column(name = "had_prior_same_organism", nullable = false)
    private Boolean hadPriorSameOrganism;

    @Column(name = "min_days_prior_same_organism")
    private Integer minDaysPriorSameOrganism;

    @Column(name = "had_prior_diff_organism", nullable = false)
    private Boolean hadPriorDiffOrganism;

    @Column(name = "min_days_prior_diff_organism")
    private Integer minDaysPriorDiffOrganism;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive;

    @Column(name = "loaded_by", nullable = false)
    private String loadedBy;

    @Column(name = "loaded_at", nullable = false)
    private OffsetDateTime loadedAt;

    /**
     * Initializes default feature flags and load timestamp before insert.
     */
    @PrePersist
    void prePersist() {
        if (resultConflict == null) resultConflict = Boolean.FALSE;
        if (hadSameClassExposure == null) {
            hadSameClassExposure = Boolean.FALSE;
        }
        if (hadDiffClassExposure == null) {
            hadDiffClassExposure = Boolean.FALSE;
        }
        if (hadPriorSameOrganism == null) {
            hadPriorSameOrganism = Boolean.FALSE;
        }
        if (hadPriorDiffOrganism == null) {
            hadPriorDiffOrganism = Boolean.FALSE;
        }
        if (isActive == null) {
            isActive = Boolean.TRUE;
        }
        if (loadedAt == null) {
            loadedAt = OffsetDateTime.now();
        }
    }
}
