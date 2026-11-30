package com.analytical.amr.controller;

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
@RequestMapping("/api/surveillance/data")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','VIEWER')")
public class SurveillanceDataBrowseController {

    private record Column(String key, String label, String expression) {}

    private static final List<Column> COLUMNS = List.of(
            new Column("record_id", "Record ID", "i.isolate_id"),
            new Column("source_record_id", "Source record ID", "i.csv_isolate_id"),
            new Column("year", "Year", "i.year::text"),
            new Column("country", "Country", "c.name"),
            new Column("state", "State", "s.name"),
            new Column("pathogen", "Pathogen", "p.species"),
            new Column("genus", "Genus", "p.genus"),
            new Column("family", "Family", "p.family"),
            new Column("phenotype", "Phenotype", "ph.name"),
            new Column("gender", "Gender", "i.gender"),
            new Column("age_group", "Age group", "ag.age_group"),
            new Column("patient_type", "Patient type", "i.patient_type"),
            new Column("specialty", "Specialty", "sp.name"),
            new Column("source", "Source", "src.name"),
            new Column("study", "Study", "i.study")
    );

    private static final String FROM = " from isolate i "
            + "join country c on c.country_id = i.country_id "
            + "left join state s on s.state_id = i.state_id "
            + "join pathogen p on p.pathogen_id = i.pathogen_id "
            + "left join phenotype ph on ph.phenotype_id = i.phenotype_id "
            + "left join age_group ag on ag.age_group_id = i.age_group_id "
            + "left join lu_specialty sp on sp.specialty_id = i.specialty_id "
            + "left join lu_source src on src.source_id = i.source_id";

    private static final String ACTIVE = "i.is_active=true and i.is_deleted=false";

    private final NamedParameterJdbcTemplate jdbc;

    @GetMapping("/tables")
    public List<Map<String, Object>> tables() {
        return List.of(Map.of(
                "name", "isolate",
                "label", "Isolates",
                "columns", COLUMNS.stream().map(Column::key).toList(),
                "columnLabels", labels()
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
            @RequestParam(required = false) List<String> selected,
            @RequestParam Map<String, String> params) {

        if (!"isolate".equals(table)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        int safePage = Math.min(10000, Math.max(0, page));
        int safeSize = Math.max(1, Math.min(size, 200));
        Query query = query(search, params, selected);

        Long total = jdbc.queryForObject("select count(*)" + FROM + query.where(), query.args(), Long.class);
        Column order = column(sort);
        String dir = "desc".equalsIgnoreCase(direction) ? "DESC" : "ASC";

        MapSqlParameterSource args = copy(query.args())
                .addValue("limit", safeSize)
                .addValue("offset", safePage * safeSize);

        String sql = "select i.isolate_id::text || ':' || i.year::text as row_key, " + selectColumns()
                + FROM + query.where() + " order by " + order.expression() + " " + dir + " nulls last, i.isolate_id limit :limit offset :offset";

        return Map.of(
                "table", "isolate",
                "columns", COLUMNS.stream().map(Column::key).toList(),
                "columnLabels", labels(),
                "rows", jdbc.queryForList(sql, args),
                "total", total == null ? 0 : total,
                "page", safePage,
                "size", safeSize
        );
    }

    @GetMapping("/isolate/{isolateId}/{year}/related")
    public Map<String, Object> related(@PathVariable long isolateId, @PathVariable int year) {
        MapSqlParameterSource args = new MapSqlParameterSource()
                .addValue("isolateId", isolateId)
                .addValue("year", year);

        String visible = " and exists (select 1 from isolate i where i.isolate_id = :isolateId and i.year = :year and i.is_active = true and i.is_deleted = false)";

        var antibiotics = jdbc.queryForList(
                "select d.name as antibiotic, d.drug_class as antibiotic_class, ar.interpretation, ar.mic_text, ar.mic_value "
                        + "from antibiotic_result ar join drug d on d.drug_id = ar.drug_id "
                        + "where ar.isolate_id = :isolateId and ar.year = :year" + visible + " order by d.name",
                args);

        var genes = jdbc.queryForList(
                "select g.name as gene, g.family, ig.detected, ig.variant "
                        + "from isolate_gene ig join gene g on g.gene_id = ig.gene_id "
                        + "where ig.isolate_id = :isolateId and ig.year = :year" + visible + " order by g.name",
                args);

        return Map.of("sections", List.of(
                section("Antibiotic results",
                        List.of("antibiotic", "antibiotic_class", "interpretation", "mic_text", "mic_value"),
                        List.of("Antibiotic", "Class", "Interpretation", "MIC text", "MIC value"),
                        antibiotics),
                section("Resistance gene detections",
                        List.of("gene", "family", "detected", "variant"),
                        List.of("Gene", "Family", "Detected", "Variant"),
                        genes)
        ));
    }

    @GetMapping(value = "/isolate/export", produces = "text/csv")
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
                + " order by " + order.expression() + " " + dir + " nulls last, i.isolate_id";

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
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"surveillance-isolates.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }

    private record Query(String where, MapSqlParameterSource args) {}

    private Query query(String search, Map<String, String> params, List<String> selected) {
        List<String> clauses = new ArrayList<>(List.of(ACTIVE));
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
            List<String> bounded = selected.stream().limit(5000).toList();
            clauses.add("(i.isolate_id::text || ':' || i.year::text) in (:selected)");
            args.addValue("selected", bounded);
        }

        return new Query(" where " + String.join(" and ", clauses), args);
    }

    private String selectColumns() {
        return COLUMNS.stream().map(c -> c.expression() + " as " + c.key()).collect(Collectors.joining(", "));
    }

    private Column column(String key) {
        return COLUMNS.stream().filter(c -> c.key().equals(key)).findFirst().orElse(COLUMNS.get(0));
    }

    private List<String> labels() {
        return COLUMNS.stream().map(Column::label).toList();
    }

    private Map<String, Object> section(String title, List<String> columns, List<String> labels, List<Map<String, Object>> rows) {
        return Map.of("title", title, "columns", columns, "columnLabels", labels, "rows", rows);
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
