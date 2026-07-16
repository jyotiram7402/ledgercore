package com.ledgercore.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Marks the start of a money movement. In the atomic design the initiation and
 * completion happen in the same transaction, but this event is still published
 * for downstream consumers (notifications, analytics) that care about intent.
 */
public record TransferInitiatedEvent(
        UUID transactionId,
        String type,
        UUID fromAccountId,
        UUID toAccountId,
        long amountMinor,
        String currency,
        Instant occurredAt
) {
}
