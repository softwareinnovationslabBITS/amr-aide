package com.analytical.amr.service;

import com.analytical.amr.entity.Country;
import com.analytical.amr.repository.CountryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CountryService {

    private final CountryRepository countryRepository;

    /** Retrieves all countries from the database. */
    public List<Country> getAllCountries() {
        log.info("Fetching all countries");
        return countryRepository.findAll();
    }

    /** Persists a new or updated country entity. */
    public Country saveCountry(Country country) {
        log.info("Saving country: {}", country.getName());
        return countryRepository.save(country);
    }

    /** Finds a country by name, ignoring case. */
    public Optional<Country> findByNameIgnoreCase(String name) {
        return getAllCountries().stream()
                .filter(c -> c.getName() != null && c.getName().equalsIgnoreCase(name))
                .findFirst();
    }
}
