package com.ledgercore.gateway.web;

import com.ledgercore.common.error.ApiError;
import com.ledgercore.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

import java.util.UUID;

/**
 * Circuit-breaker fallback: when a downstream service is failing or slow, the
 * gateway's CircuitBreaker filter forwards here instead of hanging the caller,
 * returning a clean 503 with the correlation id.
 */
@RestController
public class FallbackController {

    @RequestMapping("/fallback")
    public ResponseEntity<ApiError> fallback(ServerWebExchange exchange) {
        String traceId = exchange.getRequest().getHeaders().getFirst("X-Trace-Id");
        ApiError error = ApiError.of(
                ErrorCode.SERVICE_UNAVAILABLE,
                "The upstream service is temporarily unavailable, please retry shortly",
                traceId != null ? traceId : UUID.randomUUID().toString(),
                exchange.getRequest().getPath().value());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(error);
    }
}
