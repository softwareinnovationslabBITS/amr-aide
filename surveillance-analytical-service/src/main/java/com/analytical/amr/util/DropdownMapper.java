package com.analytical.amr.util;

import com.analytical.amr.dto.DropdownResponse;

/**
 * Utility for mapping entities to DropdownResponse.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
public class DropdownMapper {

    private DropdownMapper() {
    }

    /** Maps a key-value pair to a DropdownResponse instance. */
    public static DropdownResponse<String, String> map(String key, String value) {
        return DropdownResponse.of(key, value);
    }
}
