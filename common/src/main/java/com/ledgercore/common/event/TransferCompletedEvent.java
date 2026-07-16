package com.ledgercore.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * A money movement was applied atomically in wallet-service. Carries both legs
 * so the ledger-service can write the balanced double-entry (DEBIT
 * {@code fromAccountId}, CREDIT {@code toAccountId}) in one step.
 *
 * @param transactionId the applied transaction
 * @param type          TRANSFER / DEPOSIT / WITHDRAWAL
 * @param fromAccountId debited account
 * @param toAccountId   credited account
 * @param amountMinor   amount in minor units
 * @param currency      ISO-4217 currency code
 * @param occurredAt    when it was applied
 */
public record TransferCompletedEvent(
        UUID transactionId,
        String type,
        UUID fromAccountId,
        UUID toAccountId,
        long amountMinor,
        String currency,
        Instant occurredAt
) {
}
