package com.analytical.amr.service;

import com.analytical.amr.entity.LuSpecialty;
import com.analytical.amr.repository.LuSpecialtyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class LuSpecialtyService {

    private final LuSpecialtyRepository specialtyRepository;

    /** Retrieves all specialties from the database. */
    public List<LuSpecialty> getAllSpecialties() {
        log.info("Fetching all specialties");
        return specialtyRepository.findAll();
    }

    /** Persists a new or updated specialty entity. */
    public LuSpecialty saveSpecialty(LuSpecialty specialty) {
        log.info("Saving specialty: {}", specialty.getName());
        return specialtyRepository.save(specialty);
    }

    /** Finds a specialty by name, ignoring case. */
    public Optional<LuSpecialty> findByNameIgnoreCase(String name) {
        return getAllSpecialties().stream()
                .filter(s -> s.getName() != null && s.getName().equalsIgnoreCase(name))
                .findFirst();
    }
}
