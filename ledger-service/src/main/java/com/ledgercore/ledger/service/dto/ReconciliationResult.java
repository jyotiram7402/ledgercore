package com.ledgercore.ledger.service.dto;

import java.util.List;
import java.util.UUID;

/**
 * Proof of ledger integrity within ledger-service: total debits equal total
 * credits and every transaction's postings net to zero. Must always be balanced.
 */
public record ReconciliationResult(
        boolean balanced,
        long totalDebitsMinor,
        long totalCreditsMinor,
        List<UUID> unbalancedTransactionIds
) {
}
