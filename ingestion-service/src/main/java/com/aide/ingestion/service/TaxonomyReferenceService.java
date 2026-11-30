package com.aide.ingestion.service;

import com.aide.ingestion.dto.TaxonomyDrugDto;
import com.aide.ingestion.taxonomy.TaxonomyChanged;
import org.springframework.context.ApplicationEventPublisher;
import com.aide.ingestion.dto.TaxonomyGeneDto;
import com.aide.ingestion.dto.TaxonomyPathogenDto;
import com.aide.ingestion.entity.TaxonomyDrugMapping;
import com.aide.ingestion.entity.TaxonomyGeneMapping;
import com.aide.ingestion.entity.TaxonomyPathogenMapping;
import com.aide.ingestion.repository.TaxonomyDrugRepository;
import com.aide.ingestion.repository.TaxonomyGeneRepository;
import com.aide.ingestion.repository.TaxonomyPathogenRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class TaxonomyReferenceService {

    private final ApplicationEventPublisher events;
    private final TaxonomyDrugRepository drugRepository;
    private final TaxonomyPathogenRepository pathogenRepository;
    private final TaxonomyGeneRepository geneRepository;

    private record ReferenceSnapshot(Map<String, TaxonomyDrugDto> drugs,
                                     Map<String, TaxonomyPathogenDto> pathogens,
                                     Map<String, TaxonomyGeneDto> genes) { }
    private volatile ReferenceSnapshot snapshot = new ReferenceSnapshot(Map.of(), Map.of(), Map.of());

    @PostConstruct
    public void initCache() {
        refreshCache();
    }

    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void onApplicationReady() {
        refreshCache();
    }

    public synchronized void refreshCache() {
        log.info("Loading taxonomy dictionaries from database into memory...");
        Map<String, TaxonomyDrugDto> drugCache = new LinkedHashMap<>();
        for (TaxonomyDrugMapping drug : drugRepository.findAll()) {
            TaxonomyDrugDto dto = TaxonomyDrugDto.builder()
                    .id(drug.getId())
                    .aliasName(drug.getAliasName())
                    .canonicalName(drug.getCanonicalName())
                    .drugClass(drug.getDrugClass())
                    .awareCategory(drug.getAwareCategory())
                    .build();
            drugCache.put(drug.getAliasName().toLowerCase(Locale.ROOT), dto);
        }

        Map<String, TaxonomyPathogenDto> pathogenCache = new LinkedHashMap<>();
        for (TaxonomyPathogenMapping bug : pathogenRepository.findAll()) {
            TaxonomyPathogenDto dto = TaxonomyPathogenDto.builder()
                    .id(bug.getId())
                    .aliasSpecies(bug.getAliasSpecies())
                    .canonicalSpecies(bug.getCanonicalSpecies())
                    .genus(bug.getGenus())
                    .family(bug.getFamily())
                    .build();
            pathogenCache.put(bug.getAliasSpecies().toLowerCase(Locale.ROOT), dto);
        }

        Map<String, TaxonomyGeneDto> geneCache = new LinkedHashMap<>();
        for (TaxonomyGeneMapping gene : geneRepository.findAll()) {
            TaxonomyGeneDto dto = TaxonomyGeneDto.builder()
                    .id(gene.getId())
                    .aliasName(gene.getAliasName())
                    .canonicalName(gene.getCanonicalName())
                    .geneFamily(gene.getGeneFamily() != null ? gene.getGeneFamily() : "Unknown")
                    .build();
            geneCache.put(gene.getAliasName().toLowerCase(Locale.ROOT), dto);
        }

        snapshot = new ReferenceSnapshot(Map.copyOf(drugCache), Map.copyOf(pathogenCache), Map.copyOf(geneCache));
        log.info("Taxonomies cached: {} drugs, {} pathogens, {} genes", drugCache.size(), pathogenCache.size(), geneCache.size());
        events.publishEvent(new TaxonomyChanged());
    }

    public Map<String, Object> getReferenceMaps() {
        ReferenceSnapshot current = snapshot;
        return Map.of("drugs", current.drugs(), "pathogens", current.pathogens(), "genes", current.genes());
    }

    public List<TaxonomyDrugMapping> getAllDrugs() {
        return drugRepository.findAll();
    }

    public TaxonomyDrugMapping saveDrug(TaxonomyDrugDto dto) {
        TaxonomyDrugMapping entity = TaxonomyDrugMapping.builder()
                .id(dto.getId())
                .aliasName(dto.getAliasName().trim().toLowerCase(Locale.ROOT))
                .canonicalName(dto.getCanonicalName().trim())
                .drugClass(dto.getDrugClass().trim())
                .awareCategory(dto.getAwareCategory() != null && !dto.getAwareCategory().isBlank() ? dto.getAwareCategory().trim() : "Unknown")
                .updatedAt(LocalDateTime.now())
                .build();
        TaxonomyDrugMapping saved = drugRepository.save(entity);
        refreshCache();
        return saved;
    }

    public void deleteDrug(Long id) {
        drugRepository.deleteById(id);
        refreshCache();
    }

    public List<TaxonomyPathogenMapping> getAllPathogens() {
        return pathogenRepository.findAll();
    }

    public TaxonomyPathogenMapping savePathogen(TaxonomyPathogenDto dto) {
        TaxonomyPathogenMapping entity = TaxonomyPathogenMapping.builder()
                .id(dto.getId())
                .aliasSpecies(dto.getAliasSpecies().trim().toLowerCase(Locale.ROOT))
                .canonicalSpecies(dto.getCanonicalSpecies().trim())
                .genus(dto.getGenus().trim())
                .family(dto.getFamily().trim())
                .updatedAt(LocalDateTime.now())
                .build();
        TaxonomyPathogenMapping saved = pathogenRepository.save(entity);
        refreshCache();
        return saved;
    }

    public void deletePathogen(Long id) {
        pathogenRepository.deleteById(id);
        refreshCache();
    }

    public List<TaxonomyGeneMapping> getAllGenes() {
        return geneRepository.findAll();
    }

    public TaxonomyGeneMapping saveGene(TaxonomyGeneDto dto) {
        TaxonomyGeneMapping entity = TaxonomyGeneMapping.builder()
                .id(dto.getId())
                .aliasName(dto.getAliasName().trim().toLowerCase(Locale.ROOT))
                .canonicalName(dto.getCanonicalName().trim())
                .geneFamily(dto.getGeneFamily() != null && !dto.getGeneFamily().isBlank() ? dto.getGeneFamily().trim() : "Unknown")
                .updatedAt(LocalDateTime.now())
                .build();
        TaxonomyGeneMapping saved = geneRepository.save(entity);
        refreshCache();
        return saved;
    }

    public void deleteGene(Long id) {
        geneRepository.deleteById(id);
        refreshCache();
    }
}

