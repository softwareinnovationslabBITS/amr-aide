package com.analytical.ehr.repository;

import com.analytical.ehr.entity.DimOrganism;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Repository for organism dimension lookups.
 *
 * @author prithvish
 * @author vishrut.bhushan
 */
public interface DimOrganismRepository extends JpaRepository<DimOrganism, Integer> {
    /**
     * Finds an organism dimension row by name using case-insensitive matching.
     */
    Optional<DimOrganism> findByOrganismNameIgnoreCase(String organismName);
}
