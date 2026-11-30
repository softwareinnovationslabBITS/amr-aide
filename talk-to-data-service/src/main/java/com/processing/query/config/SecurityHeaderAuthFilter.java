package com.processing.query.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@Slf4j
public class SecurityHeaderAuthFilter extends OncePerRequestFilter {
    @Value("${jwt.secret}")
    private String identitySigningSecret;

    @Override
    protected boolean shouldNotFilterAsyncDispatch() { return true; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String userId = request.getHeader("X-User-ID");
        String email = request.getHeader("X-User-Email");
        String role = request.getHeader("X-User-Role");
        if (userId != null || role != null) {
            String timestamp = request.getHeader("X-Identity-Timestamp");
            String signature = request.getHeader("X-Identity-Signature");
            String target = request.getRequestURI() + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
            if (userId == null || userId.isBlank() || role == null || role.isBlank()
                    || !InternalIdentitySignature.verify(identitySigningSecret, request.getMethod(), target,
                    userId, email, role, timestamp, signature)) {
                SecurityContextHolder.clearContext();
                log.warn("Rejected unsigned or invalid user identity request method={} path={}", request.getMethod(), request.getRequestURI());
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid internal user identity");
                return;
            }
            var authority = new SimpleGrantedAuthority("ROLE_" + role.toUpperCase().trim());
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(userId, null, List.of(authority)));
        }
        chain.doFilter(request, response);
    }
}
