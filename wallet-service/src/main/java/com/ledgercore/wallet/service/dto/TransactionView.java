package com.ledgercore.wallet.service.dto;

import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.common.domain.TransactionStatus;
import com.ledgercore.common.domain.TransactionType;
import com.ledgercore.wallet.domain.LedgerEntry;
import com.ledgercore.wallet.domain.Transaction;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read model for a transaction and its balanced ledger postings. */
public record TransactionView(
        UUID transactionId,
        TransactionStatus status,
        TransactionType type,
        String reference,
        Instant createdAt,
        List<Entry> entries
) {
    public record Entry(UUID accountId, LedgerDirection direction, long amountMinor, String currency) {
    }

    public static TransactionView of(Transaction tx, List<LedgerEntry> entries) {
        List<Entry> mapped = entries.stream()
                .map(e -> new Entry(e.getAccountId(), e.getDirection(), e.getAmountMinor(), e.getCurrency()))
                .toList();
        return new TransactionView(tx.getId(), tx.getStatus(), tx.getType(),
                tx.getMemo(), tx.getCreatedAt(), mapped);
    }
}
