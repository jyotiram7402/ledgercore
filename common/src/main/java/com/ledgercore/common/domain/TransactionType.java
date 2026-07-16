package com.ledgercore.common.domain;

/**
 * Classifies a money-moving transaction.
 *
 * <ul>
 *   <li>{@code TRANSFER} — wallet-to-wallet movement between two USER accounts.</li>
 *   <li>{@code DEPOSIT} — money entering the system (top-up): a SYSTEM account is
 *       debited and a USER wallet credited.</li>
 *   <li>{@code WITHDRAWAL} — money leaving the system: a USER wallet is debited
 *       and a SYSTEM account credited.</li>
 *   <li>{@code REVERSAL} — a compensating transaction that reverses a prior one
 *       via new ledger entries (the originals are never mutated).</li>
 * </ul>
 */
public enum TransactionType {
    TRANSFER,
    DEPOSIT,
    WITHDRAWAL,
    REVERSAL
}
