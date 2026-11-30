package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaxonomyGeneDto {
    private Long id;
    private String aliasName;
    private String canonicalName;
    private String geneFamily;
}

