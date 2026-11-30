package com.analytical.ehr.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/clinical/charts/exploratory")
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
public class ClinicalExploratoryChartsController {
    private final NamedParameterJdbcTemplate jdbc;
    private final CacheManager cacheManager;

    @GetMapping("/{view}")
    public List<Map<String, Object>> get(@PathVariable String view,
            @RequestParam(required = false) List<String> organisms,
            @RequestParam(required = false) List<String> antibiotics,
            @RequestParam(defaultValue = "10") int minCount,
            @RequestParam(defaultValue = "10") int limit) {

        int safeMinCount = Math.max(1, Math.min(minCount, 10000));
        int safeLimit = Math.max(1, Math.min(limit, 20));

        String orgPart = organisms != null ? organisms.stream().sorted().collect(Collectors.joining(",")) : "";
        String abxPart = antibiotics != null ? antibiotics.stream().sorted().collect(Collectors.joining(",")) : "";
        String cacheKey = view + ":" + safeMinCount + ":" + safeLimit + ":" + orgPart + ":" + abxPart;

        Cache cache = cacheManager != null ? cacheManager.getCache("ehrExploratoryCharts") : null;
        if (cache != null) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> cached = cache.get(cacheKey, List.class);
            if (cached != null) {
                log.debug("Serving clinical exploratory chart '{}' from cache (key={})", view, cacheKey);
                return cached;
            }
        }

        MapSqlParameterSource args = new MapSqlParameterSource()
                .addValue("minimum", safeMinCount)
                .addValue("limit", safeLimit);
        List<String> filters = new ArrayList<>(List.of(
                "f.is_active=true", "f.susceptibility in ('Susceptible','Intermediate','Resistant')"));
        if (organisms != null && !organisms.isEmpty()) {
            filters.add("o.organism_name in (:organisms)");
            args.addValue("organisms", organisms);
        }
        if (antibiotics != null && !antibiotics.isEmpty()) {
            filters.add("a.antibiotic_name in (:antibiotics)");
            args.addValue("antibiotics", antibiotics);
        }
        String where = " where " + String.join(" and ", filters);
        String from = """
                from fact_amr f
                join dim_organism o on o.organism_id=f.organism_id
                join dim_antibiotic a on a.antibiotic_id=f.antibiotic_id
                """;
        String sql = switch (view) {
            case "top-organisms" -> """
                    select o.organism_name as label,count(*) as tested,
                    sum(case when f.susceptibility='Resistant' then 1 else 0 end) as resistant,
                    round(100.0*sum(case when f.susceptibility='Resistant' then 1 else 0 end)/nullif(count(*),0),1) as rate
                    %s%s
                    group by o.organism_name
                    having count(*)>=:minimum
                    order by resistant desc,tested desc,label asc
                    limit :limit
                    """.formatted(from, where);
            case "top-antibiotic-classes" -> """
                    select coalesce(a.antibiotic_class,'Unclassified') as label,count(*) as tested,
                    sum(case when f.susceptibility='Resistant' then 1 else 0 end) as resistant,
                    round(100.0*sum(case when f.susceptibility='Resistant' then 1 else 0 end)/nullif(count(*),0),1) as rate
                    %s%s
                    group by a.antibiotic_class
                    having count(*)>=:minimum
                    order by rate desc,tested desc,label asc
                    limit :limit
                    """.formatted(from, where);
            case "class-co-resistance" -> """
                    with culture_class as (
                    select f.job_id,f.site,f.patient_id,f.culture_order_id,
                           a.antibiotic_class as class_name,
                           bool_or(f.susceptibility='Resistant') as resistant
                    from fact_amr f
                    join dim_antibiotic a on a.antibiotic_id=f.antibiotic_id
                    join dim_organism o on o.organism_id=f.organism_id%s and a.antibiotic_class is not null
                    and lower(trim(a.antibiotic_class)) <> 'unknown'
                    group by f.job_id,f.site,f.patient_id,f.culture_order_id,a.antibiotic_class),
                    pairs as (
                    select l.class_name as class_a,r.class_name as class_b,
                           (l.resistant and r.resistant) as co_resistant
                    from culture_class l
                    join culture_class r on r.job_id=l.job_id and r.site=l.site
                        and r.patient_id=l.patient_id and r.culture_order_id=l.culture_order_id
                        and l.class_name<r.class_name)
                    select class_a,class_b,count(*) as cultures,
                    sum(case when co_resistant then 1 else 0 end) as co_resistant,
                    round(100.0*sum(case when co_resistant then 1 else 0 end)/nullif(count(*),0),1) as rate
                    from pairs
                    group by class_a,class_b
                    having count(*)>=:minimum
                    order by rate desc,cultures desc,class_a,class_b
                    limit :limit
                    """.formatted(where);
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown chart view");
        };

        log.info("Computing clinical exploratory chart '{}' from database (key={})", view, cacheKey);
        List<Map<String, Object>> result = jdbc.queryForList(sql, args);
        if (cache != null && result != null) {
            cache.put(cacheKey, result);
        }
        return result;
    }
}
