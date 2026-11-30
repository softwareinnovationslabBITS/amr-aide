package com.analytical.amr.repository;

import com.analytical.amr.entity.Drug;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DrugRepository extends JpaRepository<Drug, Long> {

	/** Returns all distinct non-null drug classes in alphabetical order. */
	@Query("SELECT DISTINCT d.drugClass FROM Drug d WHERE d.drugClass IS NOT NULL AND d.drugClass <> '' ORDER BY d.drugClass")
	List<String> findDistinctDrugClasses();
}
