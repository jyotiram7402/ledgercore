package com.ledgercore.wallet.service.dto;

import java.util.List;
import java.util.UUID;

/**
 * Proof of ledger integrity. In a correct system {@code balanced} is always
 * {@code true}: total debits equal total credits, the signed sum of all
 * balances is zero, and no account's materialized balance disagrees with the
 * sum of its ledger entries.
 */
public record ReconciliationResult(
        boolean balanced,
        long totalDebitsMinor,
        long totalCreditsMinor,
        long sumOfBalancesMinor,
        List<UUID> mismatchedAccountIds
) {
}
