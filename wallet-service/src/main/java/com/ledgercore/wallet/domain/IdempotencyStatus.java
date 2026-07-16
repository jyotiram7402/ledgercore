package com.ledgercore.wallet.domain;

/** Lifecycle of a stored idempotency key. */
public enum IdempotencyStatus {
    PENDING,
    COMPLETED,
    FAILED
}
