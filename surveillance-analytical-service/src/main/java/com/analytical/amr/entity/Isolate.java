package com.analytical.amr.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Entity class for storing Individual Isolates.
 *
 * @author vishrut.bhushan
 * @version 2.0
 */
@Data
@Entity
@Table(
    name = "isolate",
    uniqueConstraints = @UniqueConstraint(
        name = "uc_isolate_source_csv_id_year",
        columnNames = {"source_upload_id", "csv_isolate_id", "year"}
    )
)
public class Isolate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long isolateId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "country_id", nullable = false)
    private Country country;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "state_id")
    private State state;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pathogen_id", nullable = false)
    private Pathogen pathogen;

    @Column(name = "year", nullable = false)
    private Integer year;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "phenotype_id")
    private Phenotype phenotype;

    @Column(length = 20)
    @Enumerated(EnumType.STRING)
    private Gender gender;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "age_group_id")
    private AgeGroup ageGroup;

    @Column(length = 20)
    @Enumerated(EnumType.STRING)
    private PatientType patientType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "specialty_id")
    private LuSpecialty specialty;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_id")
    private LuSource source;

    @Column(length = 50)
    private String study;

    @Column(nullable = false, length = 100)
    private String csvIsolateId;

    @Column(name = "source_upload_id", columnDefinition = "uuid")
    private UUID sourceUploadId;

    @Column(name = "is_deleted", nullable = false)
    private Boolean isDeleted = false;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "created_by", length = 255)
    private String createdBy;

    @Column(name = "updated_by", length = 255)
    private String updatedBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public enum Gender {
        MALE, FEMALE, OTHER, UNKNOWN
    }

    public enum PatientType {
        INPATIENT, OUTPATIENT, UNKNOWN
    }

    @OneToMany(mappedBy = "isolate", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AntibioticResult> antibioticResults = new ArrayList<>();

    @OneToMany(mappedBy = "isolate", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<IsolateGene> isolateGenes = new ArrayList<>();

    @PrePersist
    public void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.isDeleted == null) {
            this.isDeleted = false;
        }
        if (this.isActive == null) {
            this.isActive = true;
        }
        if (this.updatedBy == null) {
            this.updatedBy = this.createdBy;
        }
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
