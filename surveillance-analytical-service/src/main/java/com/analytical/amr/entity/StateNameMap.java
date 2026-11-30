package com.analytical.amr.entity;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * State name normalization mapping.
 */
public class StateNameMap {
    public static final Map<String, String> STATE_NAME_MAP;

    static {
        Map<String, String> map = new HashMap<>();
        map.put("Washington DC", "District of Columbia");
        STATE_NAME_MAP = Collections.unmodifiableMap(map);
    }

    private StateNameMap() {
    }
}
