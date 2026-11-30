package com.aide.ingestion.repository;

import com.aide.ingestion.entity.TaxonomyPathogenMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TaxonomyPathogenRepository extends JpaRepository<TaxonomyPathogenMapping, Long> {
    Optional<TaxonomyPathogenMapping> findByAliasSpeciesIgnoreCase(String aliasSpecies);
}

