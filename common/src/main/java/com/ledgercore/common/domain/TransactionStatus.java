package com.ledgercore.common.domain;

/**
 * Lifecycle of a money-moving transaction.
 *
 * <p>{@code PENDING} -> {@code COMPLETED} on success; {@code PENDING} ->
 * {@code FAILED} when a step cannot be applied; {@code REVERSED} once a
 * completed transaction has been compensated by reversing ledger entries
 * (the original entries are never mutated or deleted).
 */
public enum TransactionStatus {
    PENDING,
    COMPLETED,
    FAILED,
    REVERSED
}
