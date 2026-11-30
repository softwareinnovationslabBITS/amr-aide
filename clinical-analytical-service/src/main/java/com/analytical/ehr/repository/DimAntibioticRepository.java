package com.analytical.ehr.repository;

import com.analytical.ehr.entity.DimAntibiotic;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Repository for antibiotic dimension lookups.
 *
 * @author prithvish
 * @author vishrut.bhushan
 */
public interface DimAntibioticRepository extends JpaRepository<DimAntibiotic, Integer> {
    /**
     * Finds an antibiotic dimension row by name using case-insensitive matching.
     */
    Optional<DimAntibiotic> findByAntibioticNameIgnoreCase(String antibioticName);
}
