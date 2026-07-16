package com.ledgercore.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * A completed transaction was compensated by a reversal. The ledger-service
 * writes new reversing entries (CREDIT {@code fromAccountId}, DEBIT
 * {@code toAccountId}) under {@code reversalTransactionId} — the original
 * entries are never mutated (append-only correction).
 *
 * @param reversalTransactionId the compensating transaction
 * @param originalTransactionId the transaction being reversed
 * @param type                  original transaction type
 * @param fromAccountId         originally debited account (now credited back)
 * @param toAccountId           originally credited account (now debited back)
 * @param amountMinor           amount in minor units
 * @param currency              ISO-4217 currency code
 * @param occurredAt            when the reversal was applied
 */
public record TransferReversedEvent(
        UUID reversalTransactionId,
        UUID originalTransactionId,
        String type,
        UUID fromAccountId,
        UUID toAccountId,
        long amountMinor,
        String currency,
        Instant occurredAt
) {
}
