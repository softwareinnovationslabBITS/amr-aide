package com.analytical.ehr.config;

import com.analytical.ehr.repository.FactAmrRepository;
import com.analytical.ehr.util.DropdownMapper;
import com.analytical.ehr.util.MetadataProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Configures metadata providers for EHR dropdown endpoints.
 */
@Configuration
public class MetadataProviderConfig {

    @Bean(name = "ehrMetadataProviderMap")
    public Map<String, MetadataProvider> metadataProviderMap(FactAmrRepository factAmrRepository) {
        Map<String, MetadataProvider> providerMap = new HashMap<>();

        providerMap.put("organisms", () -> factAmrRepository.findDistinctAntibiogramOrganisms().stream()
                .map(value -> DropdownMapper.map(value, value))
                .toList());

        providerMap.put("antibiotics", () -> factAmrRepository.findDistinctAntibiogramAntibiotics().stream()
                .map(value -> DropdownMapper.map(value, value))
                .toList());

        return providerMap;
    }
}
