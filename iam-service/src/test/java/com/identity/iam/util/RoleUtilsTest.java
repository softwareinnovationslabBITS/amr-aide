package com.identity.iam.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoleUtilsTest {

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void returnsHeadersWhenRequestContextExists() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RoleUtils.USER_ID_HEADER, "42");
        request.addHeader(RoleUtils.ROLE_HEADER, "ADMIN");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertEquals("42", RoleUtils.getUserIdFromRequest());
        assertEquals("ADMIN", RoleUtils.getRoleFromRequest());
        assertTrue(RoleUtils.isAdmin());
        assertFalse(RoleUtils.isViewer());
    }

    @Test
    void defaultsToViewerWhenRoleMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertEquals("VIEWER", RoleUtils.getRoleFromRequest());
        assertTrue(RoleUtils.isViewer());
    }

    @Test
    void requireAdminThrowsForNonAdmin() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RoleUtils.ROLE_HEADER, "VIEWER");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThrows(SecurityException.class, RoleUtils::requireAdmin);
    }

    @Test
    void returnsNullUserWhenNoRequestContext() {
        assertNull(RoleUtils.getUserIdFromRequest());
    }
}
