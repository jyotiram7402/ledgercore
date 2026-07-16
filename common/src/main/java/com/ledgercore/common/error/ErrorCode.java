package com.ledgercore.common.error;

/**
 * Stable, machine-readable error codes returned in API error responses.
 * Clients should branch on these codes, not on human-readable messages.
 */
public enum ErrorCode {
    VALIDATION_FAILED,
    WALLET_NOT_FOUND,
    TRANSACTION_NOT_FOUND,
    INSUFFICIENT_FUNDS,
    CURRENCY_MISMATCH,
    IDEMPOTENCY_CONFLICT,
    CONCURRENT_MODIFICATION,
    REVERSAL_NOT_ALLOWED,
    DUPLICATE_WALLET,
    FORBIDDEN,
    UNAUTHORIZED,
    RATE_LIMITED,
    SERVICE_UNAVAILABLE,
    INTERNAL_ERROR
}
