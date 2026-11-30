package com.aide.ingestion.service;

import com.aide.ingestion.dto.TaxonomyDrugDto;
import com.aide.ingestion.dto.TaxonomyGeneDto;
import com.aide.ingestion.entity.TaxonomyDrugMapping;
import com.aide.ingestion.entity.TaxonomyGeneMapping;
import com.aide.ingestion.repository.TaxonomyDrugRepository;
import com.aide.ingestion.repository.TaxonomyGeneRepository;
import com.aide.ingestion.repository.TaxonomyPathogenRepository;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TaxonomyReferenceServiceTest {
    private final TaxonomyDrugRepository drugs = mock(TaxonomyDrugRepository.class);
    private final TaxonomyPathogenRepository pathogens = mock(TaxonomyPathogenRepository.class);
    private final TaxonomyGeneRepository genes = mock(TaxonomyGeneRepository.class);
    private final TaxonomyReferenceService service = new TaxonomyReferenceService(org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class), drugs, pathogens, genes);

    @Test
    void refreshingReferencesDoesNotMutateAnInFlightSnapshot() {
        var first = TaxonomyDrugMapping.builder().aliasName("first").canonicalName("First").build();
        var second = TaxonomyDrugMapping.builder().aliasName("second").canonicalName("Second").build();
        when(drugs.findAll()).thenReturn(List.of(first), List.of(second));
        service.refreshCache();
        Map<?, ?> original = (Map<?, ?>) service.getReferenceMaps().get("drugs");
        service.refreshCache();
        assertTrue(original.containsKey("first"));
        assertFalse(original.containsKey("second"));
        assertTrue(((Map<?, ?>) service.getReferenceMaps().get("drugs")).containsKey("second"));
        assertThrows(UnsupportedOperationException.class, original::clear);
    }

    @Test
    void missingAwareDoesNotDefaultToAnInventedWatchCategory() {
        when(drugs.save(any())).thenAnswer(call -> call.getArgument(0));
        var saved = service.saveDrug(TaxonomyDrugDto.builder()
                .aliasName("example").canonicalName("Example").drugClass("Example class").build());
        assertEquals("Unknown", saved.getAwareCategory());
    }

    @Test
    void cachingGenesLoadsFromRepositoryIntoReferenceMaps() {
        var gene = TaxonomyGeneMapping.builder().aliasName("ndm").canonicalName("NDM").geneFamily("MBL").build();
        when(genes.findAll()).thenReturn(List.of(gene));
        service.refreshCache();
        Map<?, ?> geneMap = (Map<?, ?>) service.getReferenceMaps().get("genes");
        assertTrue(geneMap.containsKey("ndm"));
    }
}
