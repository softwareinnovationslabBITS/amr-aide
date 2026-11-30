/**
 * Enumeration of available user roles within the IAM system.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.entity;

public enum UserRole {

    ADMIN("admin", "Administrator - Full system access"),
    VIEWER("viewer", "Viewer - Read-only access");

    private final String code;
    private final String description;

    UserRole(String code, String description) {
        this.code = code;
        this.description = description;
    }

    /** Returns the short code for this role. */
    public String getCode() {
        return code;
    }

    /** Returns a human-readable description of this role. */
    public String getDescription() {
        return description;
    }

    /** Returns true if this role is ADMIN. */
    public boolean isAdmin() {
        return this == ADMIN;
    }

    /** Returns true if this role is VIEWER. */
    public boolean isViewer() {
        return this == VIEWER;
    }
}
