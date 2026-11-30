package com.analytical.amr.service;

import com.analytical.amr.entity.YearLookup;
import com.analytical.amr.repository.YearLookupRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class YearLookupService {

    private final YearLookupRepository yearLookupRepository;

    /** Retrieves all year lookup entries. */
    public List<YearLookup> getAllYears() {
        log.info("Fetching all years");
        return yearLookupRepository.findAll();
    }

    /** Persists a new or updated year lookup entry. */
    public YearLookup saveYear(YearLookup year) {
        log.info("Saving year: {}", year.getYear());
        return yearLookupRepository.save(year);
    }
}
