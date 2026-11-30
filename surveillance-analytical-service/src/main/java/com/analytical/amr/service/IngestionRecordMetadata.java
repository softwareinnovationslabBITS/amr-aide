package com.analytical.amr.service;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Describes serialized canonical records independently of physical database tables. */
@Service
@RequiredArgsConstructor
public class IngestionRecordMetadata {
    private final ObjectMapper mapper;

    @SuppressWarnings("unchecked")
    public Map<String, Object> describe(Class<?> recordType, java.util.Set<String> managedFields) {
        Map<String, Object> fields =
                (Map<String, Object>) describe(mapper.constructType(recordType));
        managedFields.forEach(fields::remove);
        return fields;
    }

    private Object describe(JavaType type) {
        if (type.isCollectionLikeType()) return List.of(describe(type.getContentType()));
        Class<?> raw = type.getRawClass();
        if (raw.isPrimitive() || raw.isEnum() || raw.getPackageName().startsWith("java."))
            return raw.getSimpleName();
        Map<String, Object> properties = new LinkedHashMap<>();
        mapper.getSerializationConfig().introspect(type).findProperties().stream()
                .filter(property -> property.couldSerialize())
                .forEach(
                        property ->
                                properties.put(
                                        property.getName(), describe(property.getPrimaryType())));
        return properties;
    }
}
