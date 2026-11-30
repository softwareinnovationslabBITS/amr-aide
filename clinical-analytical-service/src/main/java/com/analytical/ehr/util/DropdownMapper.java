package com.analytical.ehr.util;

import com.analytical.ehr.dto.DropdownResponse;

/**
 * Utility mapper for dropdown options.
 */
public final class DropdownMapper {

    private DropdownMapper() {
    }

    public static DropdownResponse<String, String> map(String key, String value) {
        return DropdownResponse.of(key, value);
    }
}
