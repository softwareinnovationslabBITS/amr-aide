package com.processing.query.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class SecurityHeaderAuthFilterTest {
    private static final String SECRET = "unit-test-signing-secret-with-32-bytes";
    private final SecurityHeaderAuthFilter filter = new SecurityHeaderAuthFilter();

    @BeforeEach
    void configureKey() {
        ReflectionTestUtils.setField(filter, "identitySigningSecret", SECRET);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void setsAuthenticationOnlyForRequestBoundSignedIdentity() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/query/conversations");
        request.setQueryString("page=1");
        String target = request.getRequestURI() + "?page=1";
        String timestamp = Long.toString(System.currentTimeMillis());
        request.addHeader("X-User-ID", "123");
        request.addHeader("X-User-Email", "admin@example.com");
        request.addHeader("X-User-Role", "admin");
        request.addHeader("X-Identity-Timestamp", timestamp);
        request.addHeader("X-Identity-Signature", InternalIdentitySignature.sign(
                SECRET, "GET", target, "123", "admin@example.com", "admin", timestamp));

        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = Mockito.mock(FilterChain.class);
        filter.doFilterInternal(request, response, chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("123", SecurityContextHolder.getContext().getAuthentication().getPrincipal());
        assertEquals("ROLE_ADMIN", SecurityContextHolder.getContext().getAuthentication().getAuthorities().iterator().next().getAuthority());
        verify(chain, times(1)).doFilter(request, response);
    }

    @Test
    void rejectsUnsignedForgedRoleBeforeController() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/query/conversations");
        request.addHeader("X-User-ID", "123");
        request.addHeader("X-User-Role", "admin");

        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = Mockito.mock(FilterChain.class);
        filter.doFilterInternal(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain, never()).doFilter(request, response);
    }

    @Test
    void leavesAuthenticationUnsetWhenHeadersMissing() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = Mockito.mock(FilterChain.class);

        filter.doFilterInternal(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain, times(1)).doFilter(request, response);
    }
}
