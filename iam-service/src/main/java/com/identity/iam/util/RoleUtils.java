/**
 * Utility class for extracting user identity and role from the current HTTP request context.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.identity.iam.util;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;

public class RoleUtils {

    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String ROLE_HEADER = "X-Role";

    /** Extracts the user ID from the current request's X-User-Id header. */
    public static String getUserIdFromRequest() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest request = attrs.getRequest();
            return request.getHeader(USER_ID_HEADER);
        }
        return null;
    }

    /** Extracts the role from the current request's X-Role header, defaulting to VIEWER. */
    public static String getRoleFromRequest() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest request = attrs.getRequest();
            String role = request.getHeader(ROLE_HEADER);
            if (role != null && !role.isEmpty()) {
                return role;
            }
        }
        return "VIEWER";
    }

    /** Returns true if the current request has the ADMIN role. */
    public static boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(getRoleFromRequest());
    }

    /** Returns true if the current request has the VIEWER role. */
    public static boolean isViewer() {
        return "VIEWER".equalsIgnoreCase(getRoleFromRequest());
    }

    /** Throws a SecurityException if the current request is not an ADMIN. */
    public static void requireAdmin() {
        if (!isAdmin()) {
            throw new SecurityException("Access denied: ADMIN role required");
        }
    }
}
