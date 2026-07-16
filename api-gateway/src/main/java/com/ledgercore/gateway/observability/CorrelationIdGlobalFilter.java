package com.ledgercore.gateway.observability;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Establishes the correlation id at the edge: if the incoming request has no
 * {@code X-Trace-Id}, one is generated. The header is added to the forwarded
 * request (so downstream services log the same id) and echoed on the response.
 * Runs before rate limiting so even a 429 carries the id.
 */
@Component
public class CorrelationIdGlobalFilter implements GlobalFilter, Ordered {

    public static final String TRACE_HEADER = "X-Trace-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String existing = exchange.getRequest().getHeaders().getFirst(TRACE_HEADER);
        String traceId = (existing != null && !existing.isBlank()) ? existing : UUID.randomUUID().toString();

        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .header(TRACE_HEADER, traceId)
                .build();
        exchange.getResponse().getHeaders().set(TRACE_HEADER, traceId);

        return chain.filter(exchange.mutate().request(mutated).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
