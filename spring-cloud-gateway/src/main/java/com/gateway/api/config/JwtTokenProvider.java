/**
 * Validates JWT tokens and extracts claims for use in the API gateway authentication filter.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.gateway.api.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import io.jsonwebtoken.io.Decoders;
import jakarta.annotation.PostConstruct;

import javax.crypto.SecretKey;

@Slf4j
@Component
public class JwtTokenProvider {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.issuer}")
    private String jwtIssuer;

    private SecretKey getSigningKey() {
        byte[] keyBytes = Decoders.BASE64.decode(jwtSecret);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    @PostConstruct
    void validateKeyLength() {
        byte[] decoded = Decoders.BASE64.decode(jwtSecret);
        log.debug("JWT signing key length = {} bits", decoded.length * 8);
    }

    /** Validates the JWT and returns its claims, or null if invalid. */
    public Claims validateToken(String token) {
        try {
            return Jwts.parserBuilder()
                    .setSigningKey(getSigningKey())
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (JwtException e) {
            log.warn("JWT validation failed: {}", e.getMessage());
            return null;
        }
    }

    /** Extracts the user ID (subject) from the token. */
    public String extractUserId(String token) {
        try {
            Claims claims = validateToken(token);
            if (claims == null)
                return null;
            return claims.getSubject();
        } catch (Exception e) {
            log.warn("Failed to extract userId from token: {}", e.getMessage());
            return null;
        }
    }

    /** Extracts the user email from the token claims. */
    public String extractEmail(String token) {
        try {
            Claims claims = validateToken(token);
            if (claims == null)
                return null;
            return (String) claims.get("email");
        } catch (Exception e) {
            log.warn("Failed to extract email from token: {}", e.getMessage());
            return null;
        }
    }

    /** Extracts the user role from the token claims. */
    public String extractRole(String token) {
        try {
            Claims claims = validateToken(token);
            if (claims == null)
                return null;
            return (String) claims.get("role");
        } catch (Exception e) {
            log.warn("Failed to extract role from token: {}", e.getMessage());
            return null;
        }
    }
}
