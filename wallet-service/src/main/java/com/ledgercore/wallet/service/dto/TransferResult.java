package com.ledgercore.wallet.service.dto;

import com.ledgercore.common.domain.TransactionStatus;
import com.ledgercore.common.domain.TransactionType;
import com.ledgercore.common.money.Money;
import com.ledgercore.wallet.domain.Transaction;

import java.time.Instant;
import java.util.UUID;

/**
 * Result of a money-moving operation. Also the object stored (as JSON) in the
 * idempotency record so a replayed request returns the identical response.
 */
public record TransferResult(
        UUID transactionId,
        TransactionStatus status,
        TransactionType type,
        UUID fromAccountId,
        UUID toAccountId,
        long amountMinor,
        String amount,
        String currency,
        String reference,
        Instant createdAt
) {
    public static TransferResult of(Transaction tx, UUID fromAccountId, UUID toAccountId, Money amount) {
        return new TransferResult(
                tx.getId(),
                tx.getStatus(),
                tx.getType(),
                fromAccountId,
                toAccountId,
                amount.minorUnits(),
                amount.toMajorAmount().toPlainString(),
                amount.currencyCode(),
                tx.getMemo(),
                tx.getCreatedAt());
    }
}
