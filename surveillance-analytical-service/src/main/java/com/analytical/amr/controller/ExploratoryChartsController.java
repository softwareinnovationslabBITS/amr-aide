package com.analytical.amr.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/surveillance/charts/exploratory")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
public class ExploratoryChartsController {
    private final NamedParameterJdbcTemplate jdbc;

    @GetMapping("/{view}")
    public List<Map<String, Object>> get(@PathVariable String view,
            @RequestParam(required = false) List<String> antibioticClasses,
            @RequestParam(required = false) List<String> pathogenGenus,
            @RequestParam(required = false) List<String> countries,
            @RequestParam(defaultValue = "90") double threshold,
            @RequestParam(defaultValue = "10") int minCount,
            @RequestParam(defaultValue = "10") int limit) {
        MapSqlParameterSource args = new MapSqlParameterSource()
                .addValue("limit", Math.max(1, Math.min(limit, 20)))
                .addValue("minimum", Math.max(1, Math.min(minCount, 10000)))
                .addValue("threshold", Math.max(0, Math.min(100, threshold)));
        List<String> filters = new ArrayList<>(List.of("i.is_active=true", "i.is_deleted=false"));
        addFilter(filters, args, "d.drug_class", "classes", antibioticClasses);
        addFilter(filters, args, "p.genus", "genera", pathogenGenus);
        if (countries != null && !countries.isEmpty()) {
            filters.add("i.country_id in (select c.country_id from country c where c.iso3 in (:countries))");
            args.addValue("countries", countries);
        }
        String where = " where " + String.join(" and ", filters);
        String sql = switch (view) {
            case "top-pathogens" -> """
                    select p.species as label, count(*) as tested,
                    sum(case when ar.interpretation='RESISTANT' then 1 else 0 end) as resistant,
                    round(100.0*sum(case when ar.interpretation='RESISTANT' then 1 else 0 end)/nullif(count(*),0),1) as rate
                    from antibiotic_result ar
                    join isolate i on i.isolate_id=ar.isolate_id and i.year=ar.year
                    join pathogen p on p.pathogen_id=i.pathogen_id
                    join drug d on d.drug_id=ar.drug_id%s and ar.interpretation in ('RESISTANT','INTERMEDIATE','SUSCEPTIBLE')
                    group by p.species
                    having count(*) >= :minimum
                    order by resistant desc, tested desc, label asc
                    limit :limit
                    """.formatted(where);
            case "top-antibiotics" -> """
                    select d.name as label, count(*) as tested,
                    sum(case when ar.interpretation='RESISTANT' then 1 else 0 end) as resistant,
                    round(100.0*sum(case when ar.interpretation='RESISTANT' then 1 else 0 end)/nullif(count(*),0),1) as rate
                    from antibiotic_result ar
                    join isolate i on i.isolate_id=ar.isolate_id and i.year=ar.year
                    join pathogen p on p.pathogen_id=i.pathogen_id
                    join drug d on d.drug_id=ar.drug_id%s and ar.interpretation in ('RESISTANT','INTERMEDIATE','SUSCEPTIBLE')
                    group by d.name
                    having count(*) >= :minimum
                    order by resistant desc, tested desc, label asc
                    limit :limit
                    """.formatted(where);
            case "pathogen-class-heatmap" -> """
                    select p.genus as pathogen, coalesce(d.drug_class,'Unclassified') as antibiotic_class, count(*) as tested,
                    round(100.0*sum(case when ar.interpretation='RESISTANT' then 1 else 0 end)/nullif(count(*),0),1) as rate
                    from antibiotic_result ar
                    join isolate i on i.isolate_id=ar.isolate_id and i.year=ar.year
                    join pathogen p on p.pathogen_id=i.pathogen_id
                    join drug d on d.drug_id=ar.drug_id%s and ar.interpretation in ('RESISTANT','INTERMEDIATE','SUSCEPTIBLE')
                    group by p.genus, d.drug_class
                    having count(*) >= :minimum
                    order by p.genus, d.drug_class
                    """.formatted(where);
            case "high-resistance-pairs" -> """
                    select p.species as pathogen, d.name as antibiotic, count(*) as tested,
                    sum(case when ar.interpretation='RESISTANT' then 1 else 0 end) as resistant,
                    round(100.0*sum(case when ar.interpretation='RESISTANT' then 1 else 0 end)/nullif(count(*),0),1) as rate
                    from antibiotic_result ar
                    join isolate i on i.isolate_id=ar.isolate_id and i.year=ar.year
                    join pathogen p on p.pathogen_id=i.pathogen_id
                    join drug d on d.drug_id=ar.drug_id%s and ar.interpretation in ('RESISTANT','INTERMEDIATE','SUSCEPTIBLE')
                    group by p.species,d.name
                    having count(*) >= :minimum and 100.0*sum(case when ar.interpretation='RESISTANT' then 1 else 0 end)/nullif(count(*),0) >= :threshold
                    order by rate desc,tested desc,pathogen,antibiotic
                    limit :limit
                    """.formatted(where);
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown chart view");
        };
        return jdbc.queryForList(sql, args);
    }

    private void addFilter(List<String> filters, MapSqlParameterSource args,
            String column, String key, List<String> values) {
        if (values != null && !values.isEmpty()) {
            filters.add(column + " in (:" + key + ")");
            args.addValue(key, values);
        }
    }
}
