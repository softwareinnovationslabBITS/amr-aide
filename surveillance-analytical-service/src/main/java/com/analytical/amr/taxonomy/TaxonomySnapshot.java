package com.analytical.amr.taxonomy;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class TaxonomySnapshot {
    public record Drug(String name, String drugClass, String aware) {}
    public record Pathogen(String species, String genus, String family) {}
    private final Map<String, Drug> drugs;
    private final Map<String, Pathogen> pathogens;

    public TaxonomySnapshot(List<Map<String, String>> drugRows, List<Map<String, String>> pathogenRows) {
        Map<String, Drug> drugIndex = new HashMap<>();
        for (var row : drugRows) {
            Drug drug = new Drug(value(row.get("canonicalName")), value(row.get("drugClass")), value(row.get("awareCategory")));
            drugIndex.put(key(row.get("aliasName")), drug);
        }
        for (var row : drugRows) {
            Drug drug = drugIndex.get(key(row.get("aliasName")));
            drugIndex.putIfAbsent(key(drug.name()), drug);
        }
        Map<String, Pathogen> pathogenIndex = new HashMap<>();
        for (var row : pathogenRows) {
            Pathogen pathogen = new Pathogen(value(row.get("canonicalSpecies")), value(row.get("genus")), value(row.get("family")));
            pathogenIndex.put(key(row.get("aliasSpecies")), pathogen);
        }
        for (var row : pathogenRows) {
            Pathogen pathogen = pathogenIndex.get(key(row.get("aliasSpecies")));
            pathogenIndex.putIfAbsent(key(pathogen.species()), pathogen);
        }
        drugs = Map.copyOf(drugIndex);
        pathogens = Map.copyOf(pathogenIndex);
    }

    private Drug registeredDrug(String name) {
        Drug match = drugs.get(key(name));
        if (match == null && name != null) {
            match = drugs.get(key(name.replaceAll("\\([^)]*\\)", " ")));
        }
        return match;
    }

    public Drug drug(String name) {
        return drug(name, "Unknown", "Unknown");
    }

    public Drug drug(String name, String sourceClass, String sourceAware) {
        Drug match = registeredDrug(name);
        return match == null ? new Drug(value(name), value(sourceClass), value(sourceAware)) : match;
    }

    public Pathogen pathogen(String species, String sourceGenus, String sourceFamily) {
        Pathogen mapped = pathogen(species);
        boolean registered = pathogens.containsKey(key(species)) || pathogens.containsKey(key(mapped.genus()));
        String genus = registered || sourceGenus == null || sourceGenus.isBlank()
                ? mapped.genus() : sourceGenus.trim().replaceAll("[^A-Za-z0-9]+$", "");
        String family = mapped.family();
        if ("Unknown".equals(family)) {
            Pathogen group = pathogens.get(key(sourceFamily));
            family = group == null ? value(sourceFamily) : group.family();
        }
        return new Pathogen(mapped.species(), genus, family);
    }

    public Pathogen pathogen(String species) {
        Pathogen match = pathogens.get(key(species));
        if (match != null) return match;
        String clean = value(species).replaceAll("(?i)^zzz+", "").replaceAll("\\s+", " ").trim();
        if (clean.isBlank()) clean = "Unknown";
        String fallbackGenus = null;
        for (String token : clean.split("\\s+")) {
            String candidate = token.replaceAll("^[^A-Za-z0-9]+|[^A-Za-z0-9]+$", "");
            if (candidate.isBlank()) continue;
            Pathogen genusMatch = pathogens.get(key(candidate));
            if (genusMatch != null) {
                if (!"Unknown".equals(genusMatch.genus())) {
                    return new Pathogen(clean, genusMatch.genus(), genusMatch.family());
                }
            } else if (fallbackGenus == null) {
                fallbackGenus = candidate;
            }
        }
        return new Pathogen(clean, fallbackGenus == null ? "Unknown" : fallbackGenus, "Unknown");
    }

    private static String key(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replaceAll("[_/\\\\-]+", " ").replaceAll("\\s+", " ");
    }

    private static String value(String value) {
        return value == null || value.isBlank() ? "Unknown" : value.trim();
    }
}
