package com.analytical.amr.repository;

import com.analytical.amr.entity.Phenotype;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PhenotypeRepository extends JpaRepository<Phenotype, Long> {
}
