package com.identity.iam.config;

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
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals("/health") || path.equals("/auth/health") || path.equals("/auth/login") || path.equals("/auth/verify-otp") || path.equals("/auth/forgot-password") || path.equals("/auth/reset-password") || path.equals("/auth/extend-token") || path.equals("/auth/logout") || path.equals("/auth/validate") || path.startsWith("/auth/signup/") || path.equals("/auth/signup") || path.startsWith("/actuator/") || path.equals("/actuator") || path.equals("/error");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        String userId = request.getHeader("X-User-ID");
        String email = request.getHeader("X-User-Email");
        String role = request.getHeader("X-User-Role");
        boolean hasIdentityMaterial = userId != null || email != null || role != null
                || request.getHeader("X-Identity-Timestamp") != null
                || request.getHeader("X-Identity-Signature") != null;
        if (hasIdentityMaterial) {
            String timestamp = request.getHeader("X-Identity-Timestamp");
            String signature = request.getHeader("X-Identity-Signature");
            String target = path + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
            if (userId == null || userId.isBlank() || role == null || role.isBlank()
                    || !InternalIdentitySignature.verify(identitySigningSecret, request.getMethod(), target,
                    userId, email, role, timestamp, signature)) {
                SecurityContextHolder.clearContext();
                log.warn("Rejected unsigned or invalid user identity method={} path={}",
                        request.getMethod(), path);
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
