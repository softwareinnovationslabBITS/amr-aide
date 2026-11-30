package com.analytical.amr.repository;

import com.analytical.amr.entity.YearLookup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface YearLookupRepository extends JpaRepository<YearLookup, Integer> {
}
