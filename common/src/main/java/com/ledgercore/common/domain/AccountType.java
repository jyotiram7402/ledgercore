package com.ledgercore.common.domain;

/**
 * The role an account plays in the double-entry ledger.
 *
 * <ul>
 *   <li>{@code USER} — a normal customer wallet. Must never go negative.</li>
 *   <li>{@code SYSTEM} — an internal counterparty for money entering/leaving the
 *       system (top-ups, withdrawals). Balances against user credits/debits so
 *       the books stay balanced. May carry a negative balance.</li>
 *   <li>{@code LIABILITY} — represents funds the platform owes (e.g. the total
 *       float held on behalf of users).</li>
 * </ul>
 */
public enum AccountType {
    USER,
    SYSTEM,
    LIABILITY
}
