/**
 * Reactive Web filter that attaches a trace ID to every request.
 * Installs the ID as an MDC value for logging and forwards it downstream via response header.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
package com.gateway.api.filter;

import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
@Order(1)
public class TraceIdFilter implements WebFilter {

    public static final String TRACE_HEADER = "X-Trace-ID";

    /** Assigns or propagates a trace ID and stores it in MDC for correlated logging. */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String traceId = request.getHeaders().getFirst(TRACE_HEADER);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }

        final String resolvedTraceId = traceId;
        ServerHttpResponse response = exchange.getResponse();
        // Use set (not add) so the gateway header overwrites any upstream X-Trace-ID,
        // preventing duplicate trace headers reaching the client.
        response.getHeaders().set(TRACE_HEADER, resolvedTraceId);

        ServerHttpRequest mutatedRequest = request.mutate()
                .header(TRACE_HEADER, resolvedTraceId)
                .build();

        ServerWebExchange mutatedExchange = exchange.mutate().request(mutatedRequest).build();

        MDC.put("traceId", resolvedTraceId);
        return chain.filter(mutatedExchange)
                .doFinally(signal -> MDC.remove("traceId"));
    }
}
