package com.ledgercore.gateway.ratelimit;

/**
 * A simple thread-safe token bucket with lazy (on-demand) refill. Tokens
 * accumulate at {@code refillPerSecond} up to {@code capacity}; each allowed
 * request consumes one. No background threads — refill is computed from elapsed
 * time on each call.
 */
public class TokenBucket {

    private final long capacity;
    private final double refillPerSecond;

    private double tokens;
    private long lastRefillNanos;

    public TokenBucket(long capacity, double refillPerSecond) {
        this.capacity = capacity;
        this.refillPerSecond = refillPerSecond;
        this.tokens = capacity;
        this.lastRefillNanos = System.nanoTime();
    }

    /** Attempt to consume one token; returns true if allowed. */
    public synchronized boolean tryConsume() {
        refill();
        if (tokens >= 1.0) {
            tokens -= 1.0;
            return true;
        }
        return false;
    }

    private void refill() {
        long now = System.nanoTime();
        double elapsedSeconds = (now - lastRefillNanos) / 1_000_000_000.0;
        if (elapsedSeconds > 0) {
            tokens = Math.min(capacity, tokens + elapsedSeconds * refillPerSecond);
            lastRefillNanos = now;
        }
    }
}
