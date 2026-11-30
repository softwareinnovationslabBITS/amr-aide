package com.analytical.amr.service;

import com.analytical.amr.entity.Pathogen;
import com.analytical.amr.repository.PathogenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PathogenService {

    private final PathogenRepository pathogenRepository;

    /** Retrieves all pathogens from the database. */
    public List<Pathogen> getAllPathogens() {
        log.info("Fetching all pathogens");
        return pathogenRepository.findAll();
    }

    /** Persists a new or updated pathogen entity. */
    public Pathogen savePathogen(Pathogen pathogen) {
        log.info("Saving pathogen: {}", pathogen.getSpecies());
        return pathogenRepository.save(pathogen);
    }

    /** Finds a pathogen by species name, ignoring case. */
    public Optional<Pathogen> findBySpeciesIgnoreCase(String species) {
        return getAllPathogens().stream()
                .filter(p -> p.getSpecies() != null && p.getSpecies().equalsIgnoreCase(species))
                .findFirst();
    }

    /** Returns a list of distinct pathogen family names. */
    public List<String> getUniqueFamilies() {
        return pathogenRepository.findDistinctFamilies();
    }

    /** Returns a list of distinct pathogen genera (first token of species). */
    public List<String> getUniqueGenera() {
        return pathogenRepository.findDistinctGenera();
    }
}
