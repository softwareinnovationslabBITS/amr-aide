package com.analytical.amr.service;

import com.analytical.amr.entity.AgeGroup;
import com.analytical.amr.repository.AgeGroupRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AgeGroupService {

    private final AgeGroupRepository ageGroupRepository;

    /** Retrieves all age groups from the database. */
    public List<AgeGroup> getAllAgeGroups() {
        log.info("Fetching all age groups");
        return ageGroupRepository.findAll();
    }

    /** Persists a new or updated age group entity. */
    public AgeGroup saveAgeGroup(AgeGroup ageGroup) {
        log.info("Saving age group: {}", ageGroup.getAgeGroup());
        return ageGroupRepository.save(ageGroup);
    }

    /** Finds an age group by label, ignoring case. */
    public Optional<AgeGroup> findByAgeGroupIgnoreCase(String ageGroup) {
        return getAllAgeGroups().stream()
                .filter(ag -> ag.getAgeGroup() != null && ag.getAgeGroup().equalsIgnoreCase(ageGroup))
                .findFirst();
    }
}
