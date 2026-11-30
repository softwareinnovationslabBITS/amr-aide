package com.aide.ingestion.repository;

import com.aide.ingestion.entity.TaxonomyDrugMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TaxonomyDrugRepository extends JpaRepository<TaxonomyDrugMapping, Long> {
    Optional<TaxonomyDrugMapping> findByAliasNameIgnoreCase(String aliasName);
}

