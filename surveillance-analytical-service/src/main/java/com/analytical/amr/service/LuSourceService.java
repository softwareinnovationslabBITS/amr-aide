package com.analytical.amr.service;

import com.analytical.amr.entity.LuSource;
import com.analytical.amr.repository.LuSourceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class LuSourceService {

    private final LuSourceRepository luSourceRepository;

    /** Retrieves all specimen sources from the database. */
    public List<LuSource> getAllSources() {
        log.info("Fetching all sources");
        return luSourceRepository.findAll();
    }

    /** Persists a new or updated source entity. */
    public LuSource saveSource(LuSource source) {
        log.info("Saving source: {}", source.getName());
        return luSourceRepository.save(source);
    }

    /** Finds a source by name, ignoring case. */
    public Optional<LuSource> findByNameIgnoreCase(String name) {
        return getAllSources().stream()
                .filter(s -> s.getName() != null && s.getName().equalsIgnoreCase(name))
                .findFirst();
    }
}
