package com.analytical.ehr.repository;

import com.analytical.ehr.entity.DimPatient;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for patient dimension persistence.
 *
 * @author prithvish
 * @author vishrut.bhushan
 */
public interface DimPatientRepository extends JpaRepository<DimPatient, String> {
}
