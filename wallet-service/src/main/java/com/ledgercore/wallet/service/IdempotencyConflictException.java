package com.ledgercore.wallet.service;

/**
 * Thrown when an idempotency key is reused in a way that is not a clean replay:
 * either a request with the same key is still in-flight, or the same key was
 * supplied with a different request payload.
 */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String key, String reason) {
        super("Idempotency conflict for key '" + key + "': " + reason);
    }
}
