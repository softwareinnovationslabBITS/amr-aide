package com.analytical.amr.service;

import com.analytical.amr.entity.AgeGroup;
import com.analytical.amr.repository.AgeGroupRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgeGroupServiceTest {

    @Mock
    private AgeGroupRepository ageGroupRepository;

    @InjectMocks
    private AgeGroupService ageGroupService;

    @Test
    void getAllAgeGroupsDelegatesToRepository() {
        AgeGroup one = new AgeGroup();
        one.setAgeGroup("0-18");
        when(ageGroupRepository.findAll()).thenReturn(List.of(one));

        List<AgeGroup> result = ageGroupService.getAllAgeGroups();

        assertEquals(1, result.size());
        verify(ageGroupRepository).findAll();
    }

    @Test
    void saveAgeGroupDelegatesToRepository() {
        AgeGroup input = new AgeGroup();
        input.setAgeGroup("19-40");
        when(ageGroupRepository.save(input)).thenReturn(input);

        AgeGroup saved = ageGroupService.saveAgeGroup(input);

        assertEquals("19-40", saved.getAgeGroup());
        verify(ageGroupRepository).save(input);
    }

    @Test
    void findByAgeGroupIgnoreCaseMatchesIgnoringCase() {
        AgeGroup one = new AgeGroup();
        one.setAgeGroup("Adult");
        when(ageGroupRepository.findAll()).thenReturn(List.of(one));

        Optional<AgeGroup> found = ageGroupService.findByAgeGroupIgnoreCase("adult");

        assertTrue(found.isPresent());
        assertEquals("Adult", found.get().getAgeGroup());
    }
}
