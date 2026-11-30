package com.aide.ingestion.repository;

import com.aide.ingestion.entity.TaxonomyGeneMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TaxonomyGeneRepository extends JpaRepository<TaxonomyGeneMapping, Long> {
    Optional<TaxonomyGeneMapping> findByAliasNameIgnoreCase(String aliasName);
}

