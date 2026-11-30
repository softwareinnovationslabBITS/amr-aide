package com.gateway.api.filter;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @Test
    void preservesExistingTraceHeader() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api").header(TraceIdFilter.TRACE_HEADER, "gw-trace").build());

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        WebFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertEquals("gw-trace", exchange.getResponse().getHeaders().getFirst(TraceIdFilter.TRACE_HEADER));
        assertEquals("gw-trace", forwarded.get().getRequest().getHeaders().getFirst(TraceIdFilter.TRACE_HEADER));
    }

    @Test
    void generatesTraceHeaderWhenMissing() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api").build());

        filter.filter(exchange, ex -> Mono.empty()).block();

        String traceId = exchange.getResponse().getHeaders().getFirst(TraceIdFilter.TRACE_HEADER);
        assertNotNull(traceId);
        assertEquals(16, traceId.length());
    }
}
