package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaxonomyDrugDto {
    private Long id;
    private String aliasName;
    private String canonicalName;
    private String drugClass;
    private String awareCategory;

    public TaxonomyDrugDto(String drug) {
        this.canonicalName = drug;
        this.aliasName = drug;
    }

    public static TaxonomyDrugDto valueOf(String drug) {
        return TaxonomyDrugDto.builder().canonicalName(drug).aliasName(drug).build();
    }

    @Override
    public String toString() {
        return canonicalName != null ? canonicalName : (aliasName != null ? aliasName : "");
    }
}

