package com.aide.ingestion.service;

import com.aide.ingestion.dto.*;

import org.springframework.stereotype.Component;

import java.util.*;

/** The same source-preserving bundle shape is used by preview and full ingestion. */
@Component
public class ClinicalBundleBuilder {
    @FunctionalInterface
    public interface Resolver {
        Object resolve(MappingJoinDto join, Map<String, String> parent);
    }

    public Map<String, Object> build(
            MappingPlanDto plan, Map<String, String> driving, Resolver resolver) {
        Map<String, Object> bundle = new LinkedHashMap<>();
        bundle.put("cohort", new LinkedHashMap<>(driving));
        for (MappingJoinDto join : ClinicalSourceLayout.ordered(plan)) {
            Object parent = bundle.get(join.getParentRelation());
            if (!(parent instanceof Map<?, ?> map))
                throw new IllegalArgumentException(
                        "Join parent must be an object: " + join.getParentRelation());
            Map<String, String> values = new LinkedHashMap<>();
            map.forEach(
                    (key, value) -> {
                        if (value != null) values.put(key.toString(), value.toString());
                    });
            Object related = values.isEmpty() ? null : resolver.resolve(join, values);
            bundle.put(
                    join.getRelation(),
                    related != null
                            ? related
                            : join.getCardinality() == MappingJoinDto.Cardinality.MANY
                                    ? List.of()
                                    : Map.of());
        }
        Map<String, Object> selected = new LinkedHashMap<>();
        plan.getFieldSources()
                .forEach(
                        (field, source) ->
                                selected.put(
                                        field, ClinicalSourceBindings.value(bundle, plan, field)));
        bundle.put("selectedFields", selected);
        return bundle;
    }
}
