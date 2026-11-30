package com.aide.ingestion.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class TaxonomyDrug extends TaxonomyDrugDto {
    public TaxonomyDrug(Long id, String aliasName, String canonicalName, String drugClass, String awareCategory) {
        super(id, aliasName, canonicalName, drugClass, awareCategory);
    }
}

