package com.aide.ingestion.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class TaxonomyPathogen extends TaxonomyPathogenDto {
    public TaxonomyPathogen(Long id, String aliasSpecies, String canonicalSpecies, String genus, String family) {
        super(id, aliasSpecies, canonicalSpecies, genus, family);
    }
}

