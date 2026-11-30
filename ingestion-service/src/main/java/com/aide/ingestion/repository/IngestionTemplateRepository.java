package com.aide.ingestion.repository;

import com.aide.ingestion.entity.IngestionTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface IngestionTemplateRepository extends JpaRepository<IngestionTemplate, String> {
    List<IngestionTemplate> findByDomain(String domain);
    Optional<IngestionTemplate> findFirstByDomainAndFingerprintAndIsApprovedTrue(String domain, String fingerprint);

    @Modifying
    @Transactional
    @Query("update IngestionTemplate t set t.usageCount = t.usageCount + 1 where t.templateId = :templateId")
    int incrementUsage(@Param("templateId") String templateId);
}

