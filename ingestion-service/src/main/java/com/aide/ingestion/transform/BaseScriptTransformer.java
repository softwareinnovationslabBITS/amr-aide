package com.aide.ingestion.transform;

import groovy.lang.Script;
import java.util.List;
import java.util.Map;

/**
 * Base Script class for Groovy scripts that don't declare an explicit class.
 */
public abstract class BaseScriptTransformer extends Script implements DataTransformer {

    @Override
    public List<Map<String, Object>> transform(Map<String, Object> record, Map<String, Object> referenceMaps) {
        return List.of();
    }
}
