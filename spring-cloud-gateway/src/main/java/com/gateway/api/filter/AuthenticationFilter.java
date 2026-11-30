/**
 * Gateway filter that validates the Bearer JWT token and injects user identity headers before forwarding requests.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.gateway.api.filter;

import com.gateway.api.config.JwtTokenProvider;
import com.gateway.api.security.TokenBlacklistService;
import com.gateway.api.security.InternalIdentitySignature;
import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Slf4j
@Component
public class AuthenticationFilter extends AbstractGatewayFilterFactory<AuthenticationFilter.Config> {

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private TokenBlacklistService tokenBlacklistService;

    @Value("${jwt.secret}")
    private String identitySigningSecret;

    public AuthenticationFilter() {
        super(Config.class);
    }

    /** Validates the Bearer token and injects user identity headers into the downstream request. */
    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();

            String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            String token = null;

            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                token = authHeader.substring(7);
            }

            if (token == null || token.isBlank()) {
                log.warn("Missing auth token for protected endpoint: {}", request.getPath());
                return onError(exchange, "Missing authorization token", HttpStatus.UNAUTHORIZED);
            }

            final String resolvedToken = token;

            return tokenBlacklistService.isBlacklisted(resolvedToken).flatMap(blacklisted -> {
                if (Boolean.TRUE.equals(blacklisted)) {
                    return onError(exchange, "Token is revoked", HttpStatus.UNAUTHORIZED);
                }

                Claims claims = jwtTokenProvider.validateToken(resolvedToken);
                if (claims == null) {
                    log.warn("Invalid or expired JWT token");
                    return onError(exchange, "Invalid or expired token", HttpStatus.UNAUTHORIZED);
                }

                String userId = claims.getSubject();
                String userEmail = (String) claims.get("email");
                String role = (String) claims.get("role");
                String safeEmail = userEmail != null ? userEmail : "";
                String safeRole = role != null ? role : "";
                String timestamp = Long.toString(System.currentTimeMillis());
                String target = request.getURI().getRawPath()
                        + (request.getURI().getRawQuery() == null ? "" : "?" + request.getURI().getRawQuery());
                String signature = InternalIdentitySignature.sign(identitySigningSecret, request.getMethod().name(), target,
                        userId, safeEmail, safeRole, timestamp);

                ServerHttpRequest modifiedRequest = request.mutate()
                        .headers(httpHeaders -> {
                            httpHeaders.remove(HttpHeaders.AUTHORIZATION);
                            httpHeaders.remove("X-User-ID");
                            httpHeaders.remove("X-User-Email");
                            httpHeaders.remove("X-User-Role");
                            httpHeaders.remove("X-Identity-Timestamp");
                            httpHeaders.remove("X-Identity-Signature");
                            httpHeaders.set("X-User-ID", userId);
                            httpHeaders.set("X-User-Email", safeEmail);
                            httpHeaders.set("X-User-Role", safeRole);
                            httpHeaders.set("X-Identity-Timestamp", timestamp);
                            httpHeaders.set("X-Identity-Signature", signature);
                        })
                        .build();

                ServerWebExchange modifiedExchange = exchange.mutate()
                        .request(modifiedRequest)
                        .build();

                return chain.filter(modifiedExchange);
            });
        };
    }
    
    private Mono<Void> onError(ServerWebExchange exchange, String err, HttpStatus httpStatus) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(httpStatus);
        return response.setComplete();
    }

    /** Empty configuration holder required by AbstractGatewayFilterFactory. */
    public static class Config {
    }
}

