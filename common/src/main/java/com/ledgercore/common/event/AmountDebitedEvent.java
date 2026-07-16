package com.ledgercore.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * A single account was debited as part of a transaction. Keyed by
 * {@code accountId} so all movements on an account are ordered. Published for
 * downstream consumers; the ledger is written from {@link TransferCompletedEvent}.
 */
public record AmountDebitedEvent(
        UUID transactionId,
        UUID accountId,
        long amountMinor,
        String currency,
        Instant occurredAt
) {
}
