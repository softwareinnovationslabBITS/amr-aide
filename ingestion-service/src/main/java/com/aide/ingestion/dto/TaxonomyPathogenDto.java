package com.aide.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Locale;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaxonomyPathogenDto implements CharSequence {
    private Long id;
    private String aliasSpecies;
    private String canonicalSpecies;
    private String genus;
    private String family;

    public TaxonomyPathogenDto(String species) {
        this.canonicalSpecies = species;
        this.aliasSpecies = species;
    }

    public static TaxonomyPathogenDto valueOf(String species) {
        return TaxonomyPathogenDto.builder().canonicalSpecies(species).aliasSpecies(species).build();
    }

    @Override
    public int length() {
        return toString().length();
    }

    @Override
    public char charAt(int index) {
        return toString().charAt(index);
    }

    @Override
    public CharSequence subSequence(int start, int end) {
        return toString().subSequence(start, end);
    }

    public String toLowerCase() {
        return toString().toLowerCase(Locale.ROOT);
    }

    public String toLowerCase(Locale locale) {
        return toString().toLowerCase(locale);
    }

    public String toUpperCase() {
        return toString().toUpperCase(Locale.ROOT);
    }

    public String toUpperCase(Locale locale) {
        return toString().toUpperCase(locale);
    }

    public String trim() {
        return toString().trim();
    }

    public boolean isEmpty() {
        return toString().isEmpty();
    }

    public boolean isBlank() {
        return toString().isBlank();
    }

    public boolean equalsIgnoreCase(String anotherString) {
        return toString().equalsIgnoreCase(anotherString);
    }

    @Override
    public String toString() {
        return canonicalSpecies != null ? canonicalSpecies : (aliasSpecies != null ? aliasSpecies : "");
    }
}

