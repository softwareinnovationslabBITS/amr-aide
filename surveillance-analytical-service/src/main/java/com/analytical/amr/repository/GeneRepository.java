package com.analytical.amr.repository;

import com.analytical.amr.entity.Gene;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GeneRepository extends JpaRepository<Gene, Long> {
}
