package com.ledgercore.gateway.ratelimit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercore.common.error.ApiError;
import com.ledgercore.common.error.ErrorCode;
import com.ledgercore.common.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-caller rate limiting at the edge, backed by an in-memory token bucket.
 *
 * <p>The key is the authenticated user (JWT subject, parsed best-effort — the
 * gateway does not reject invalid tokens; the services do that) and falls back
 * to the client IP for anonymous/public calls. Exceeding the limit returns
 * {@code 429 Too Many Requests} with a JSON {@link ApiError}.
 *
 * <p>In-memory buckets are per-instance; for a multi-instance deployment swap in
 * a Redis-backed limiter (Spring Cloud Gateway's {@code RequestRateLimiter} with
 * {@code RedisRateLimiter}) — documented in the README.
 */
@Component
public class RateLimitingGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RateLimitingGlobalFilter.class);

    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private final JwtService jwtService;
    private final long capacity;
    private final double refillPerSecond;

    public RateLimitingGlobalFilter(ObjectMapper objectMapper,
                                    JwtService jwtService,
                                    @Value("${ledgercore.ratelimit.capacity:20}") long capacity,
                                    @Value("${ledgercore.ratelimit.refill-per-second:10}") double refillPerSecond) {
        this.objectMapper = objectMapper;
        this.jwtService = jwtService;
        this.capacity = capacity;
        this.refillPerSecond = refillPerSecond;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String key = resolveKey(exchange.getRequest());
        TokenBucket bucket = buckets.computeIfAbsent(key, k -> new TokenBucket(capacity, refillPerSecond));

        if (bucket.tryConsume()) {
            return chain.filter(exchange);
        }
        return tooManyRequests(exchange);
    }

    private String resolveKey(ServerHttpRequest request) {
        String auth = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (auth != null && auth.startsWith("Bearer ")) {
            try {
                return "user:" + jwtService.parse(auth.substring(7)).userId();
            } catch (RuntimeException ignored) {
                // Fall through to IP-based keying for invalid tokens.
            }
        }
        return "ip:" + (request.getRemoteAddress() != null
                ? request.getRemoteAddress().getAddress().getHostAddress()
                : "unknown");
    }

    private Mono<Void> tooManyRequests(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String traceId = exchange.getRequest().getHeaders().getFirst("X-Trace-Id");
        ApiError error = ApiError.of(ErrorCode.RATE_LIMITED, "Rate limit exceeded; slow down",
                traceId != null ? traceId : UUID.randomUUID().toString(),
                exchange.getRequest().getPath().value());

        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(error);
        } catch (JsonProcessingException e) {
            bytes = "{\"message\":\"Rate limit exceeded\"}".getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        log.debug("Rate limit exceeded for {}", exchange.getRequest().getPath());
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        // Run early, before routing.
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}
