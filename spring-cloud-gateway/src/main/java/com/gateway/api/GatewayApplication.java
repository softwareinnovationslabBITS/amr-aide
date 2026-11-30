/**
 * Spring Boot entry point and route configuration for the API Gateway.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.gateway.api;

import com.gateway.api.filter.AuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Mono;

@SpringBootApplication
public class GatewayApplication {

        @Value("${gateway.rate-limit.public.replenish-rate:20}")
        private int publicReplenishRate;

        @Value("${gateway.rate-limit.public.burst-capacity:40}")
        private int publicBurstCapacity;

        @Value("${gateway.rate-limit.protected.replenish-rate:120}")
        private int protectedReplenishRate;

        @Value("${gateway.rate-limit.protected.burst-capacity:240}")
        private int protectedBurstCapacity;

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }

    @Bean
    public RedisRateLimiter publicRateLimiter() {
        return new RedisRateLimiter(publicReplenishRate, publicBurstCapacity);
    }

    @Bean
        @Primary
    public RedisRateLimiter protectedRateLimiter() {
        return new RedisRateLimiter(protectedReplenishRate, protectedBurstCapacity);
    }

    @Bean
    public KeyResolver remoteAddressKeyResolver() {
        return exchange -> {
            String realIp = exchange.getRequest().getHeaders().getFirst("X-Real-IP");
            if (realIp != null && !realIp.isBlank()) {
                return Mono.just(realIp.trim());
            }
            var remoteAddress = exchange.getRequest().getRemoteAddress();
            if (remoteAddress != null) {
                String host = remoteAddress.getAddress() != null
                        ? remoteAddress.getAddress().getHostAddress()
                        : remoteAddress.getHostString();
                if (host != null && !host.isBlank()) {
                    return Mono.just(host);
                }
            }
            String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String clientIp = forwarded.split(",")[0].trim();
                return Mono.just(clientIp);
            }
            return Mono.just("unknown");
        };
    }

    /** Defines gateway routes and applies the JWT authentication filter to protected endpoints. */
    @Bean
    public RouteLocator routes(RouteLocatorBuilder builder,
            AuthenticationFilter authenticationFilter,
            RedisRateLimiter publicRateLimiter,
            RedisRateLimiter protectedRateLimiter,
            KeyResolver remoteAddressKeyResolver) {
        return builder.routes()
                .route("auth-public", r -> r
                        .path("/auth/login", "/auth/signup", "/auth/signup/**", "/auth/validate", "/auth/extend-token", "/auth/logout", "/auth/health", "/auth/verify-otp", "/auth/forgot-password", "/auth/reset-password")
                        .filters(f -> f.requestRateLimiter(c -> c
                                .setRateLimiter(publicRateLimiter)
                                .setKeyResolver(remoteAddressKeyResolver)))
                        .uri("http://iam-service:8088"))
                .route("auth-protected", r -> r
                        .path("/auth/users/**", "/auth/whoami", "/auth/admin-check")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(protectedRateLimiter)
                                        .setKeyResolver(remoteAddressKeyResolver))
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri("http://iam-service:8088"))
                .route("surveillance-analytical-service", r -> r
                        .path("/api/surveillance/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(protectedRateLimiter)
                                        .setKeyResolver(remoteAddressKeyResolver))
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri("http://surveillance-analytical-service:8081"))
                .route("clinical-analytical-service", r -> r
                        .path("/api/clinical/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(protectedRateLimiter)
                                        .setKeyResolver(remoteAddressKeyResolver))
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri("http://clinical-analytical-service:8086"))
                .route("genomic-analytical-service", r -> r
                        .path("/api/genomic/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(protectedRateLimiter)
                                        .setKeyResolver(remoteAddressKeyResolver))
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri("http://genomic-analytical-service:8087"))
                .route("job-service", r -> r
                        .path("/api/job/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(protectedRateLimiter)
                                        .setKeyResolver(remoteAddressKeyResolver))
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri("http://ingestion-service:8089"))
                .route("query-service", r -> r
                        .path("/api/query/**", "/api/talk-to-data/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(protectedRateLimiter)
                                        .setKeyResolver(remoteAddressKeyResolver))
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri("http://talk-to-data-service:8084"))
                .route("inference-service", r -> r
                        .path("/api/inference/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(protectedRateLimiter)
                                        .setKeyResolver(remoteAddressKeyResolver))
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri("http://inference-service:5001"))
                .route("ingestion-service", r -> r
                        .path("/api/ingestion/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(protectedRateLimiter)
                                        .setKeyResolver(remoteAddressKeyResolver))
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri("http://ingestion-service:8089"))
                .route("notification-service", r -> r
                        .path("/api/notifications/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(protectedRateLimiter)
                                        .setKeyResolver(remoteAddressKeyResolver))
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri("http://notification-service:8090"))
                .build();
    }
}
