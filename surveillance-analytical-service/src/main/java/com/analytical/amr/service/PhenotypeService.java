package com.analytical.amr.service;

import com.analytical.amr.entity.Phenotype;
import com.analytical.amr.repository.PhenotypeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PhenotypeService {

    private final PhenotypeRepository phenotypeRepository;

    /** Retrieves all phenotypes from the database. */
    public List<Phenotype> getAllPhenotypes() {
        log.info("Fetching all phenotypes");
        return phenotypeRepository.findAll();
    }

    /** Persists a new or updated phenotype entity. */
    public Phenotype savePhenotype(Phenotype phenotype) {
        log.info("Saving phenotype: {}", phenotype.getName());
        return phenotypeRepository.save(phenotype);
    }

    /** Finds a phenotype by name, ignoring case. */
    public Optional<Phenotype> findByNameIgnoreCase(String name) {
        return getAllPhenotypes().stream()
                .filter(ph -> ph.getName() != null && ph.getName().equalsIgnoreCase(name))
                .findFirst();
    }
}
