package com.ledgercore.common.domain;

/**
 * The side of a double-entry ledger posting.
 *
 * <p>Every transaction produces balanced postings: the sum of {@code DEBIT}
 * amounts equals the sum of {@code CREDIT} amounts for a given transaction id.
 */
public enum LedgerDirection {
    DEBIT,
    CREDIT
}
