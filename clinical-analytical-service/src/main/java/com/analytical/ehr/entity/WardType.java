package com.analytical.ehr.entity;

/**
 * Ward category labels derived from source hospital ward flags.
 *
 * @author prithvish
 * @author vishrut.bhushan
 */
public enum WardType {
    IP,
    OP,
    ICU,
    ER;

    public static WardType fromCanonical(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
