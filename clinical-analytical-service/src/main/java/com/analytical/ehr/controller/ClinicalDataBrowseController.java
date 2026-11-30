package com.analytical.ehr.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/clinical/data")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
public class ClinicalDataBrowseController {

    private record Column(String key, String label, String expression) {}

    private static final List<Column> COLUMNS = List.of(
            new Column("fact_id", "Record ID", "f.fact_id"),
            new Column("culture_order_id", "Culture ID", "f.culture_order_id"),
            new Column("patient_id", "Patient ID", "f.patient_id"),
            new Column("age_group", "Age group", "p.age_group"),
            new Column("gender", "Gender", "p.gender"),
            new Column("organism", "Organism", "o.organism_name"),
            new Column("genus", "Genus", "o.genus"),
            new Column("family", "Family", "o.family"),
            new Column("antibiotic", "Antibiotic", "a.antibiotic_name"),
            new Column("antibiotic_class", "Antibiotic class", "a.antibiotic_class"),
            new Column("aware_classification", "AWaRe classification", "a.aware_classification"),
            new Column("culture_description", "Culture description", "f.culture_description"),
            new Column("ward", "Ward", "f.ward"),
            new Column("susceptibility", "Susceptibility", "f.susceptibility"),
            new Column("result_conflict", "AST conflict", "f.result_conflict::text"),
            new Column("resistant_time_to_culture", "Resistance time to culture", "f.resistant_time_to_culture::text"),
            new Column("had_same_class_exposure", "Same-class exposure", "f.had_same_class_exposure::text"),
            new Column("min_days_same_class", "Days since same-class exposure", "f.min_days_same_class::text"),
            new Column("had_diff_class_exposure", "Different-class exposure", "f.had_diff_class_exposure::text"),
            new Column("min_days_diff_class", "Days since different-class exposure", "f.min_days_diff_class::text"),
            new Column("had_prior_same_organism", "Prior same-genus infection", "f.had_prior_same_organism::text"),
            new Column("min_days_prior_same_organism", "Days since same-genus infection", "f.min_days_prior_same_organism::text"),
            new Column("had_prior_diff_organism", "Prior different-genus infection", "f.had_prior_diff_organism::text"),
            new Column("min_days_prior_diff_organism", "Days since different-genus infection", "f.min_days_prior_diff_organism::text"),
            new Column("site", "Site", "f.site"),
            new Column("loaded_at", "Loaded at", "f.loaded_at::text")
    );

    private static final String FROM = " from fact_amr f "
            + "join dim_patient p on p.patient_id = f.patient_id "
            + "join dim_organism o on o.organism_id = f.organism_id "
            + "join dim_antibiotic a on a.antibiotic_id = f.antibiotic_id";

    private final NamedParameterJdbcTemplate jdbc;

    @GetMapping("/tables")
    public List<Map<String, Object>> tables() {
        return List.of(Map.of(
                "name", "fact_amr",
                "label", "AMR records",
                "columns", COLUMNS.stream().map(Column::key).toList(),
                "columnLabels", COLUMNS.stream().map(Column::label).toList()
        ));
    }

    @GetMapping("/{table}")
    public Map<String, Object> browse(
            @PathVariable String table,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "") String sort,
            @RequestParam(defaultValue = "asc") String direction,
            @RequestParam Map<String, String> params) {

        if (!"fact_amr".equals(table)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        int safePage = Math.min(10000, Math.max(0, page));
        int safeSize = Math.max(1, Math.min(size, 200));
        Query query = query(search, params, null);

        Long total = jdbc.queryForObject("select count(*)" + FROM + query.where(), query.args(), Long.class);
        Column order = column(sort);
        String dir = "desc".equalsIgnoreCase(direction) ? "DESC" : "ASC";

        MapSqlParameterSource args = copy(query.args())
                .addValue("limit", safeSize)
                .addValue("offset", safePage * safeSize);

        String sql = "select f.fact_id::text as row_key, " + selectColumns() + FROM + query.where()
                + " order by " + order.expression() + " " + dir + " nulls last, f.fact_id limit :limit offset :offset";

        return Map.of(
                "table", "fact_amr",
                "columns", COLUMNS.stream().map(Column::key).toList(),
                "columnLabels", COLUMNS.stream().map(Column::label).toList(),
                "rows", jdbc.queryForList(sql, args),
                "total", total == null ? 0 : total,
                "page", safePage,
                "size", safeSize
        );
    }

    @GetMapping("/fact_amr/{factId}/related")
    public Map<String, Object> related(@PathVariable long factId) {
        MapSqlParameterSource args = new MapSqlParameterSource().addValue("factId", factId);
        String sql = """
                select f.fact_id::text as record_id, f.patient_id, f.culture_order_id,
                       o.organism_name as organism, a.antibiotic_name as antibiotic,
                       a.antibiotic_class, f.susceptibility, f.resistant_time_to_culture,
                       f.culture_description, f.ward
                from fact_amr root
                join fact_amr f on f.job_id=root.job_id and f.patient_id=root.patient_id
                    and f.culture_order_id=root.culture_order_id and f.site=root.site
                join dim_organism o on o.organism_id=f.organism_id
                join dim_antibiotic a on a.antibiotic_id=f.antibiotic_id
                where root.fact_id=:factId and root.is_active=true and f.is_active=true
                    and f.fact_id <> :factId
                order by o.organism_name, a.antibiotic_name, f.fact_id
                limit 500
                """;
        var rows = jdbc.queryForList(sql, args);
        List<String> columns = List.of(
                "record_id", "patient_id", "culture_order_id", "organism",
                "antibiotic", "antibiotic_class", "susceptibility", "resistant_time_to_culture",
                "culture_description", "ward"
        );
        List<String> labels = List.of(
                "Record ID", "Patient ID", "Culture ID", "Organism",
                "Antibiotic", "Antibiotic class", "Susceptibility", "Resistance time to culture",
                "Culture description", "Ward"
        );
        return Map.of("sections", List.of(Map.of(
                "title", "Other results from this culture",
                "columns", columns,
                "columnLabels", labels,
                "rows", rows
        )));
    }

    @GetMapping(value = "/fact_amr/export", produces = "text/csv")
    public ResponseEntity<StreamingResponseBody> export(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "") String sort,
            @RequestParam(defaultValue = "asc") String direction,
            @RequestParam(required = false) List<String> selected,
            @RequestParam Map<String, String> params) {

        Query query = query(search, params, selected);
        Column order = column(sort);
        String dir = "desc".equalsIgnoreCase(direction) ? "DESC" : "ASC";
        String sql = "select " + selectColumns() + FROM + query.where()
                + " order by " + order.expression() + " " + dir + " nulls last, f.fact_id";

        StreamingResponseBody body = output -> {
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
            try {
                writer.write(String.join(",", COLUMNS.stream().map(Column::label).toList()));
                writer.write("\r\n");
                jdbc.query(sql, query.args(), rs -> {
                    try {
                        while (rs.next()) {
                            for (int i = 0; i < COLUMNS.size(); i++) {
                                if (i > 0) writer.write(',');
                                writer.write(csv(rs.getObject(COLUMNS.get(i).key())));
                            }
                            writer.write("\r\n");
                        }
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                    return null;
                });
                writer.flush();
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
        };

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"clinical-amr-records.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }

    private record Query(String where, MapSqlParameterSource args) {}

    private Query query(String search, Map<String, String> params, List<String> selected) {
        List<String> clauses = new ArrayList<>(List.of("f.is_active=true"));
        MapSqlParameterSource args = new MapSqlParameterSource();

        if (search != null && !search.isBlank()) {
            clauses.add("concat_ws(' ', " + COLUMNS.stream().map(c -> "cast(" + c.expression() + " as text)").collect(Collectors.joining(",")) + ") ilike :search");
            args.addValue("search", "%" + search.trim() + "%");
        }

        int index = 0;
        for (Column c : COLUMNS) {
            String value = params.get("filter." + c.key());
            if (value != null && !value.isBlank()) {
                String key = "f" + (index++);
                clauses.add("cast(" + c.expression() + " as text) ilike :" + key);
                args.addValue(key, "%" + value.trim() + "%");
            }
        }

        if (selected != null && !selected.isEmpty()) {
            clauses.add("f.fact_id::text in (:selected)");
            args.addValue("selected", selected.stream().limit(5000).toList());
        }

        return new Query(" where " + String.join(" and ", clauses), args);
    }

    private String selectColumns() {
        return COLUMNS.stream().map(c -> c.expression() + " as " + c.key()).collect(Collectors.joining(", "));
    }

    private Column column(String key) {
        return COLUMNS.stream().filter(c -> c.key().equals(key)).findFirst().orElse(COLUMNS.get(0));
    }

    private MapSqlParameterSource copy(MapSqlParameterSource source) {
        MapSqlParameterSource result = new MapSqlParameterSource();
        source.getValues().forEach(result::addValue);
        return result;
    }

    private String csv(Object value) {
        if (value == null) return "";
        String raw = value.toString();
        if (value instanceof String && raw.stripLeading().matches("^[=+@-].*")) {
            raw = "'" + raw;
        }
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }
}
