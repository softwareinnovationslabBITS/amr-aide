package com.processing.query.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.annotation.PostConstruct;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service resolving pathogen and antibiotic taxonomy aliases, canonical names, and drug classes by
 * dynamically querying the live ingestion-service database taxonomy endpoints over REST.
 */
@Service
@Slf4j
public class TaxonomyResolutionService {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String ingestionServiceUrl;
    private final String aiUserId;
    private final String aiUserEmail;
    private final String aiUserRole;

    private final Map<String, String> pathogenAliases = new ConcurrentHashMap<>();
    private final Map<String, String> drugAliases = new ConcurrentHashMap<>();
    private final Map<String, String> drugClassByDrug = new ConcurrentHashMap<>();
    private final Map<String, List<String>> drugsByClass = new ConcurrentHashMap<>();

    public TaxonomyResolutionService(
            RestTemplate restTemplate,
            ObjectMapper objectMapper,
            @Value("${ingestion.service.url}") String ingestionServiceUrl,
            @Value("${metadata.service.user-id:amr-ai-agent}") String aiUserId,
            @Value("${metadata.service.user-email:ai-agent@local}") String aiUserEmail,
            @Value("${metadata.service.user-role:ADMIN}") String aiUserRole) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.ingestionServiceUrl = ingestionServiceUrl.replaceAll("/+$", "");
        this.aiUserId = aiUserId;
        this.aiUserEmail = aiUserEmail;
        this.aiUserRole = aiUserRole;
    }

    @PostConstruct
    public void init() {
        refreshFromDatabase();
    }

    public synchronized void refreshFromDatabase() {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-User-ID", aiUserId);
            headers.set("X-User-Email", aiUserEmail);
            headers.set("X-User-Role", aiUserRole);
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            // Fetch live pathogens from ingestion-service
            String pathogenUrl = ingestionServiceUrl + "/api/ingestion/taxonomies/pathogens";
            ResponseEntity<String> pathogenResp =
                    restTemplate.exchange(pathogenUrl, HttpMethod.GET, entity, String.class);
            if (pathogenResp.getStatusCode().is2xxSuccessful() && pathogenResp.getBody() != null) {
                List<Map<String, Object>> pathogens =
                        objectMapper.readValue(pathogenResp.getBody(), new TypeReference<>() {});
                for (Map<String, Object> p : pathogens) {
                    Object alias = p.get("aliasSpecies");
                    Object canonical = p.get("canonicalSpecies");
                    if (alias != null && canonical != null) {
                        pathogenAliases.put(
                                alias.toString().trim().toLowerCase(Locale.ROOT),
                                canonical.toString().trim());
                    }
                }
            }

            // Fetch live drugs from ingestion-service
            String drugUrl = ingestionServiceUrl + "/api/ingestion/taxonomies/drugs";
            ResponseEntity<String> drugResp =
                    restTemplate.exchange(drugUrl, HttpMethod.GET, entity, String.class);
            if (drugResp.getStatusCode().is2xxSuccessful() && drugResp.getBody() != null) {
                List<Map<String, Object>> drugs =
                        objectMapper.readValue(drugResp.getBody(), new TypeReference<>() {});
                for (Map<String, Object> d : drugs) {
                    Object alias = d.get("aliasName");
                    Object canonical = d.get("canonicalName");
                    Object dClass = d.get("drugClass");
                    if (alias != null && canonical != null) {
                        String aliasStr = alias.toString().trim().toLowerCase(Locale.ROOT);
                        String canonicalStr = canonical.toString().trim();
                        String classStr = dClass != null ? dClass.toString().trim() : "Unknown";
                        drugAliases.put(aliasStr, canonicalStr);
                        drugClassByDrug.put(canonicalStr.toLowerCase(Locale.ROOT), classStr);
                        drugsByClass
                                .computeIfAbsent(
                                        classStr.toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                                .add(canonicalStr);
                    }
                }
            }

            log.info(
                    "Refreshed live taxonomies from ingestion-service database: {} pathogen"
                        + " aliases, {} drug mappings.",
                    pathogenAliases.size(),
                    drugAliases.size());
        } catch (Exception e) {
            log.warn(
                    "Could not fetch live taxonomies from ingestion-service ({}). Using fallback.",
                    e.getMessage());
            seedDefaults();
        }
    }

    private void seedDefaults() {
        registerPathogen("e. coli", "Escherichia coli");
        registerPathogen("ecoli", "Escherichia coli");
        registerPathogen("escherichia coli", "Escherichia coli");
        registerPathogen("k. pneumoniae", "Klebsiella pneumoniae");
        registerPathogen("kpneumoniae", "Klebsiella pneumoniae");
        registerPathogen("klebsiella pneumoniae", "Klebsiella pneumoniae");
        registerPathogen("s. aureus", "Staphylococcus aureus");
        registerPathogen("saureus", "Staphylococcus aureus");
        registerPathogen("staphylococcus aureus", "Staphylococcus aureus");
        registerPathogen("p. aeruginosa", "Pseudomonas aeruginosa");
        registerPathogen("paeruginosa", "Pseudomonas aeruginosa");
        registerPathogen("pseudomonas aeruginosa", "Pseudomonas aeruginosa");
        registerPathogen("a. baumannii", "Acinetobacter baumannii");
        registerPathogen("acinetobacter baumannii", "Acinetobacter baumannii");

        registerDrug("carbapenem", "Carbapenem", "Carbapenem");
        registerDrug("carbapenems", "Carbapenem", "Carbapenem");
        registerDrug("meropenem", "Meropenem", "Carbapenem");
        registerDrug("mem", "Meropenem", "Carbapenem");
        registerDrug("imipenem", "Imipenem", "Carbapenem");
        registerDrug("ipm", "Imipenem", "Carbapenem");
        registerDrug("ertapenem", "Ertapenem", "Carbapenem");
        registerDrug("etp", "Ertapenem", "Carbapenem");
        registerDrug("doripenem", "Doripenem", "Carbapenem");
    }

    private void registerPathogen(String alias, String canonical) {
        pathogenAliases.put(alias.toLowerCase(Locale.ROOT), canonical);
    }

    private void registerDrug(String alias, String canonical, String drugClass) {
        String cleanAlias = alias.toLowerCase(Locale.ROOT);
        drugAliases.put(cleanAlias, canonical);
        drugClassByDrug.put(canonical.toLowerCase(Locale.ROOT), drugClass);
        drugsByClass
                .computeIfAbsent(drugClass.toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                .add(canonical);
    }

    public Map<String, Object> resolveTaxonomy(String term) {
        if (term == null || term.isBlank()) {
            return Map.of("error", "Term must not be blank");
        }
        if (pathogenAliases.isEmpty() && drugAliases.isEmpty()) {
            refreshFromDatabase();
        }

        String clean = term.trim().toLowerCase(Locale.ROOT);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("term", term);

        for (Map.Entry<String, List<String>> entry : drugsByClass.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(clean)
                    || entry.getKey().contains(clean)
                    || clean.contains(entry.getKey())) {
                result.put("matchType", "DRUG_CLASS");
                result.put(
                        "canonicalDrugClass",
                        entry.getValue().isEmpty()
                                ? entry.getKey()
                                : drugClassByDrug.get(
                                        entry.getValue().get(0).toLowerCase(Locale.ROOT)));
                result.put("memberDrugs", entry.getValue().stream().distinct().toList());
                return result;
            }
        }

        if (pathogenAliases.containsKey(clean)) {
            result.put("matchType", "PATHOGEN");
            result.put("canonicalSpecies", pathogenAliases.get(clean));
            return result;
        }

        for (Map.Entry<String, String> entry : pathogenAliases.entrySet()) {
            if (entry.getKey().contains(clean) || clean.contains(entry.getKey())) {
                result.put("matchType", "PATHOGEN");
                result.put("canonicalSpecies", entry.getValue());
                return result;
            }
        }

        if (drugAliases.containsKey(clean)) {
            String canonical = drugAliases.get(clean);
            result.put("matchType", "DRUG");
            result.put("canonicalDrug", canonical);
            String dClass = drugClassByDrug.get(canonical.toLowerCase(Locale.ROOT));
            if (dClass != null) {
                result.put("drugClass", dClass);
            }
            return result;
        }

        for (Map.Entry<String, String> entry : drugAliases.entrySet()) {
            if (entry.getKey().contains(clean) || clean.contains(entry.getKey())) {
                String canonical = entry.getValue();
                result.put("matchType", "DRUG");
                result.put("canonicalDrug", canonical);
                String dClass = drugClassByDrug.get(canonical.toLowerCase(Locale.ROOT));
                if (dClass != null) {
                    result.put("drugClass", dClass);
                }
                return result;
            }
        }

        result.put("matchType", "UNKNOWN");
        result.put(
                "message",
                "No taxonomy mapping found for '" + term + "'. Use get_unique_values directly.");
        return result;
    }
}
