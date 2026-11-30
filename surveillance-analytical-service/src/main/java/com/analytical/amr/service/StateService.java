package com.analytical.amr.service;

import com.analytical.amr.entity.State;
import com.analytical.amr.repository.StateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class StateService {

    private final StateRepository stateRepository;

    /** Retrieves all states from the database. */
    public List<State> getAllStates() {
        log.info("Fetching all states");
        return stateRepository.findAll();
    }

    /** Persists a new or updated state entity. */
    public State saveState(State state) {
        log.info("Saving state: {}", state.getName());
        return stateRepository.save(state);
    }

    /** Finds a state by name, ignoring case. */
    public Optional<State> findByNameIgnoreCase(String name) {
        return getAllStates().stream()
                .filter(s -> s.getName() != null && s.getName().equalsIgnoreCase(name))
                .findFirst();
    }
}
