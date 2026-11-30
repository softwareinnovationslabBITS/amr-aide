package com.analytical.amr.repository;

import com.analytical.amr.entity.Pathogen;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PathogenRepository extends JpaRepository<Pathogen, Long> {

    /** Returns all distinct non-null pathogen family names in alphabetical order. */
    @Query("SELECT DISTINCT trim(p.family) FROM Pathogen p WHERE p.family IS NOT NULL AND trim(p.family) <> '' ORDER BY trim(p.family)")
    List<String> findDistinctFamilies();

    /** Returns distinct stored pathogen genera in alphabetical order. */
    @Query("SELECT DISTINCT trim(p.genus) FROM Pathogen p WHERE p.genus IS NOT NULL AND trim(p.genus) <> '' ORDER BY trim(p.genus)")
    List<String> findDistinctGenera();
}
