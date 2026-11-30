package com.analytical.ehr.service;

import com.analytical.ehr.dto.AntibiogramData;
import com.analytical.ehr.repository.FactAmrRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AntibiogramServiceTest {

    @Mock
    private FactAmrRepository factAmrRepository;

    @Mock
    private CacheManager cacheManager;

    @Mock
    private Cache cache;

    @InjectMocks
    private AntibiogramService service;

    @Test
    void generateAntibiogramCachedReturnsCachedEntryWhenPresent() {
        AntibiogramData cached = AntibiogramData.builder().totalIsolates(5).build();
        when(cacheManager.getCache("antibiogram")).thenReturn(cache);
        when(cache.get("all", AntibiogramData.class)).thenReturn(cached);

        AntibiogramData result = service.generateAntibiogramCached();

        assertEquals(5, result.getTotalIsolates());
        verify(factAmrRepository, never()).findAllAntibiogramFactRows();
    }

    @Test
    void generateAntibiogramNonCachedReturnsEmptyWhenNoFacts() {
        when(factAmrRepository.findAllAntibiogramFactRows()).thenReturn(Collections.emptyList());

        AntibiogramData result = service.generateAntibiogramNonCached(Collections.emptyList(), Collections.emptyList());

        assertNotNull(result);
        assertEquals(0, result.getTotalIsolates());
        assertEquals(0, result.getAntibioticClasses().size());
    }

    @Test
    void generateAntibiogramWithFiltersUsesCachedBaseDataAndFiltersInMemory() {
        AntibiogramData cached = AntibiogramData.builder()
                .totalIsolates(30)
                .antibioticClasses(Collections.emptyList())
                .organismData(java.util.Map.of(
                        "Organism A", com.analytical.ehr.dto.OrganismResistanceData.builder()
                                .organismName("Organism A")
                                .totalIsolates(10)
                                .resistancePercentages(Collections.emptyMap())
                                .pairStats(Collections.emptyMap())
                                .build(),
                        "Organism B", com.analytical.ehr.dto.OrganismResistanceData.builder()
                                .organismName("Organism B")
                                .totalIsolates(20)
                                .resistancePercentages(Collections.emptyMap())
                                .pairStats(Collections.emptyMap())
                                .build()
                ))
                .build();
        when(cacheManager.getCache("antibiogram")).thenReturn(cache);
        when(cache.get("all", AntibiogramData.class)).thenReturn(cached);

        AntibiogramData result = service.generateAntibiogram(Collections.singletonList("Organism A"), Collections.emptyList());

        assertEquals(10, result.getTotalIsolates());
        assertEquals(1, result.getOrganismData().size());
        assertNotNull(result.getOrganismData().get("Organism A"));
        verify(factAmrRepository, never()).findAllAntibiogramFactRows();
    }
}
