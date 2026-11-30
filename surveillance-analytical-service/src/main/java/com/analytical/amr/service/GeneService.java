package com.analytical.amr.service;

import com.analytical.amr.entity.Gene;
import com.analytical.amr.repository.GeneRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class GeneService {

    private final GeneRepository geneRepository;

    /** Retrieves all genes from the database. */
    public List<Gene> getAllGenes() {
        log.info("Fetching all genes");
        return geneRepository.findAll();
    }

    /** Persists a new or updated gene entity. */
    public Gene saveGene(Gene gene) {
        log.info("Saving gene: {}", gene.getName());
        return geneRepository.save(gene);
    }

    /** Finds a gene by name, ignoring case. */
    public Optional<Gene> findByNameIgnoreCase(String name) {
        return getAllGenes().stream()
                .filter(g -> g.getName() != null && g.getName().equalsIgnoreCase(name))
                .findFirst();
    }
}
