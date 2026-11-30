package com.analytical.amr.service;

import com.analytical.amr.entity.Drug;
import com.analytical.amr.repository.DrugRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class DrugService {

    private final DrugRepository drugRepository;

    /** Retrieves all drugs from the database. */
    public List<Drug> getAllDrugs() {
        log.info("Fetching all drugs");
        return drugRepository.findAll();
    }

    /** Persists a new or updated drug entity. */
    public Drug saveDrug(Drug drug) {
        log.info("Saving drug: {}", drug.getName());
        return drugRepository.save(drug);
    }

    /** Finds a drug by name, ignoring case. */
    public Optional<Drug> findByNameIgnoreCase(String name) {
        return getAllDrugs().stream()
                .filter(d -> d.getName() != null && d.getName().equalsIgnoreCase(name))
                .findFirst();
    }

    /** Returns a list of distinct antibiotic classes. */
    public List<String> getUniqueDrugClasses() {
        return drugRepository.findDistinctDrugClasses().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(v -> !v.isEmpty() && !"Unknown".equalsIgnoreCase(v))
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }
}
