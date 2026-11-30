package com.aide.ingestion.tools;

import com.aide.ingestion.dto.MappingJoinDto;

import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

import java.util.*;

/** Provides unverified identifier and parent-relationship hints from source headers. */
@Component
@Slf4j
public class RelationalJoinInferenceTool {

    private static final Set<String> ORDER_KEYS =
            Set.of(
                    "orderprocidcoded",
                    "orderproccoded",
                    "orderproidcoded",
                    "cultureorderid",
                    "orderid",
                    "orderuid",
                    "specimenid",
                    "accession");

    private static final Set<String> PATIENT_KEYS =
            Set.of("anonid", "patientid", "patid", "patient", "subjectid", "patientuid");

    private static final Set<String> ENCOUNTER_KEYS =
            Set.of(
                    "patenccsnidcoded",
                    "patencsnidcoded",
                    "patientencounterid",
                    "encounterid",
                    "encounteridcoded",
                    "visitid",
                    "visitidcoded",
                    "encounteruid");

    @Data
    @Builder
    public static class InferredArchivePlan {
        private String testsTable;
        private String ordersTable;
        private String encountersTable;
        private String patientsTable;
        private String sharedOrderKey;
        private boolean multiTableHierarchyDetected;
        private List<MappingJoinDto> inferredJoins;

        public String toPromptGuidance() {
            if (!multiTableHierarchyDetected) return "";
            StringBuilder sb = new StringBuilder();
            sb.append("HEADER-BASED RELATIONSHIP HINTS (verify with source evidence):\n");
            if (testsTable != null) {
                sb.append("- Susceptibility Tests Table: ").append(testsTable).append("\n");
            }
            if (ordersTable != null) {
                sb.append("- Microbiology Orders Table: ").append(ordersTable).append("\n");
            }
            if (sharedOrderKey != null) {
                sb.append("- Driving Foreign Key: ").append(sharedOrderKey).append("\n");
            }
            if (encountersTable != null) {
                sb.append("- Encounters Table: ").append(encountersTable).append("\n");
            }
            if (patientsTable != null) {
                sb.append("- Patients Demographics Table: ").append(patientsTable).append("\n");
            }
            if (inferredJoins != null && !inferredJoins.isEmpty())
                sb.append("- Candidate source-object relationships: ")
                        .append(
                                new com.fasterxml.jackson.databind.ObjectMapper()
                                        .valueToTree(inferredJoins)
                                        .toString())
                        .append("\n");
            sb.append(
                    "- These suggestions are not a validated join plan; selected related rows"
                        + " remain separate objects or lists.\n");
            return sb.toString();
        }
    }

    public Map<String, List<String>> identifierHints(List<String> headers) {
        return Map.of(
                "personIdentifiers",
                headers.stream().filter(header -> PATIENT_KEYS.contains(clean(header))).toList(),
                "encounterIdentifiers",
                headers.stream().filter(header -> ENCOUNTER_KEYS.contains(clean(header))).toList(),
                "cultureOrderIdentifiers",
                headers.stream().filter(header -> ORDER_KEYS.contains(clean(header))).toList());
    }

    public InferredArchivePlan infer(Map<String, List<String>> headersByFile) {
        if (headersByFile == null || headersByFile.size() < 2) {
            return InferredArchivePlan.builder().multiTableHierarchyDetected(false).build();
        }

        Map<String, Set<String>> normalizedHeaders = new HashMap<>();
        headersByFile.forEach(
                (file, headers) -> {
                    Set<String> set = new HashSet<>();
                    if (headers != null) {
                        headers.forEach(h -> set.add(clean(h)));
                    }
                    normalizedHeaders.put(file, set);
                });

        // If an archive already contains a unified driver table with both organism and antibiotic
        // columns,
        // it is not a normalized 3NF split schema; standard commonKeys resolution should prevail.
        boolean hasCombinedDriver =
                normalizedHeaders.values().stream()
                        .anyMatch(
                                h ->
                                        hasAny(h, ORDER_KEYS)
                                                && containsAny(
                                                        h,
                                                        "organism",
                                                        "pathogen",
                                                        "species",
                                                        "isolatedorganism")
                                                && containsAny(
                                                        h,
                                                        "antibiotic",
                                                        "antimicrobialagent",
                                                        "drug",
                                                        "medication",
                                                        "ast",
                                                        "susceptibility"));
        if (hasCombinedDriver) {
            return InferredArchivePlan.builder().multiTableHierarchyDetected(false).build();
        }

        String testsTable = null;
        String ordersTable = null;
        String encountersTable = null;
        String patientsTable = null;

        for (Map.Entry<String, Set<String>> entry : normalizedHeaders.entrySet()) {
            String file = entry.getKey();
            if (clean(file).contains("prior")) continue;
            Set<String> h = entry.getValue();

            boolean hasOrderKey = hasAny(h, ORDER_KEYS);
            boolean hasOrganism =
                    containsAny(h, "organism", "pathogen", "species", "isolatedorganism");
            boolean hasAntibiotic =
                    containsAny(
                            h,
                            "antibiotic",
                            "antimicrobialagent",
                            "drug",
                            "medication",
                            "ast",
                            "susceptibility");

            if (hasOrderKey && hasAntibiotic && !hasOrganism) {
                testsTable = file;
            } else if (hasOrderKey && hasOrganism && !hasAntibiotic) {
                ordersTable = file;
            } else if (containsAny(h, "ward", "unit", "admission", "discharge")
                    && hasAny(h, ENCOUNTER_KEYS)) {
                encountersTable = file;
            } else if (containsAny(h, "gender", "birthdate", "age", "comorbidity")
                    && hasAny(h, PATIENT_KEYS)) {
                patientsTable = file;
            }
        }

        if (testsTable != null && ordersTable != null) {
            // Find shared order key
            String sharedOrderKey =
                    findSharedKey(
                            headersByFile.get(testsTable),
                            headersByFile.get(ordersTable),
                            ORDER_KEYS);
            log.info(
                    "Detected normalized 3NF clinical archive: tests={}, orders={}, sharedKey={}",
                    testsTable,
                    ordersTable,
                    sharedOrderKey);

            List<MappingJoinDto> joins = new ArrayList<>();
            if (sharedOrderKey != null) {
                joins.add(
                        MappingJoinDto.builder()
                                .relation("orders")
                                .sourceFile(ordersTable)
                                .parentRelation("cohort")
                                .drivingKeys(List.of(sharedOrderKey))
                                .relatedKeys(
                                        List.of(
                                                matchingKey(
                                                        headersByFile.get(ordersTable),
                                                        sharedOrderKey)))
                                .cardinality(MappingJoinDto.Cardinality.ONE)
                                .build());
            }

            if (encountersTable != null) {
                List<String> drivingCandidates = new ArrayList<>();
                if (headersByFile.get(ordersTable) != null)
                    drivingCandidates.addAll(headersByFile.get(ordersTable));
                if (headersByFile.get(testsTable) != null)
                    drivingCandidates.addAll(headersByFile.get(testsTable));
                String sharedEncounterKey =
                        findSharedKey(
                                drivingCandidates,
                                headersByFile.get(encountersTable),
                                ENCOUNTER_KEYS);
                if (sharedEncounterKey != null) {
                    String parent =
                            joins.stream().anyMatch(join -> join.getRelation().equals("orders"))
                                            && hasColumn(
                                                    headersByFile.get(ordersTable),
                                                    sharedEncounterKey)
                                    ? "orders"
                                    : hasColumn(headersByFile.get(testsTable), sharedEncounterKey)
                                            ? "cohort"
                                            : null;
                    if (parent != null)
                        joins.add(
                                MappingJoinDto.builder()
                                        .relation("ward")
                                        .sourceFile(encountersTable)
                                        .parentRelation(parent)
                                        .drivingKeys(List.of(sharedEncounterKey))
                                        .relatedKeys(
                                                List.of(
                                                        matchingKey(
                                                                headersByFile.get(encountersTable),
                                                                sharedEncounterKey)))
                                        .cardinality(MappingJoinDto.Cardinality.ONE)
                                        .build());
                }
            }

            if (patientsTable != null) {
                List<String> drivingCandidates = new ArrayList<>();
                if (encountersTable != null && headersByFile.get(encountersTable) != null)
                    drivingCandidates.addAll(headersByFile.get(encountersTable));
                if (headersByFile.get(ordersTable) != null)
                    drivingCandidates.addAll(headersByFile.get(ordersTable));
                if (headersByFile.get(testsTable) != null)
                    drivingCandidates.addAll(headersByFile.get(testsTable));
                String sharedPatientKey =
                        findSharedKey(
                                drivingCandidates, headersByFile.get(patientsTable), PATIENT_KEYS);
                if (sharedPatientKey != null) {
                    String parent =
                            joins.stream().anyMatch(join -> join.getRelation().equals("ward"))
                                            && hasColumn(
                                                    headersByFile.get(encountersTable),
                                                    sharedPatientKey)
                                    ? "ward"
                                    : joins.stream()
                                                            .anyMatch(
                                                                    join ->
                                                                            join.getRelation()
                                                                                    .equals(
                                                                                            "orders"))
                                                    && hasColumn(
                                                            headersByFile.get(ordersTable),
                                                            sharedPatientKey)
                                            ? "orders"
                                            : hasColumn(
                                                            headersByFile.get(testsTable),
                                                            sharedPatientKey)
                                                    ? "cohort"
                                                    : null;
                    if (parent != null)
                        joins.add(
                                MappingJoinDto.builder()
                                        .relation("demographics")
                                        .sourceFile(patientsTable)
                                        .parentRelation(parent)
                                        .drivingKeys(List.of(sharedPatientKey))
                                        .relatedKeys(
                                                List.of(
                                                        matchingKey(
                                                                headersByFile.get(patientsTable),
                                                                sharedPatientKey)))
                                        .cardinality(MappingJoinDto.Cardinality.ONE)
                                        .build());
                }
            }

            return InferredArchivePlan.builder()
                    .testsTable(testsTable)
                    .ordersTable(ordersTable)
                    .encountersTable(encountersTable)
                    .patientsTable(patientsTable)
                    .sharedOrderKey(sharedOrderKey)
                    .multiTableHierarchyDetected(true)
                    .inferredJoins(joins)
                    .build();
        }

        return InferredArchivePlan.builder().multiTableHierarchyDetected(false).build();
    }

    private static boolean hasColumn(List<String> headers, String key) {
        return headers != null
                && headers.stream().anyMatch(header -> clean(header).equals(clean(key)));
    }

    private static String matchingKey(List<String> headers, String key) {
        return headers.stream()
                .filter(header -> clean(header).equals(clean(key)))
                .findFirst()
                .orElseThrow();
    }

    private static String findSharedKey(
            List<String> leftHeaders, List<String> rightHeaders, Set<String> targetKeys) {
        if (leftHeaders == null || rightHeaders == null) return null;
        for (String l : leftHeaders) {
            String lClean = clean(l);
            if (targetKeys.contains(lClean)) {
                for (String r : rightHeaders) {
                    if (lClean.equals(clean(r))) {
                        return l;
                    }
                }
            }
        }
        return null;
    }

    private static boolean hasAny(Set<String> headers, Set<String> targetKeys) {
        return headers.stream().anyMatch(targetKeys::contains);
    }

    private static boolean containsAny(Set<String> headers, String... targets) {
        for (String target : targets) {
            String cleanTarget = clean(target);
            for (String h : headers) {
                if (h.contains(cleanTarget)) return true;
            }
        }
        return false;
    }

    private static String clean(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
