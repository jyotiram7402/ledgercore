package com.ledgercore.wallet.domain;

import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.common.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A single immutable double-entry posting.
 *
 * <p>Ledger entries are <b>append-only</b>: there are no setters and the service
 * never issues UPDATE/DELETE against this table. Corrections are made by writing
 * new (reversing) entries. Amounts are always positive; {@link LedgerDirection}
 * carries the sign (CREDIT increases the account balance, DEBIT decreases it).
 */
@Entity
@Table(name = "ledger_entry")
public class LedgerEntry {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "transaction_id", nullable = false, updatable = false)
    private UUID transactionId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 6, updatable = false)
    private LedgerDirection direction;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerEntry() {
        // for JPA
    }

    private LedgerEntry(UUID transactionId, UUID accountId, LedgerDirection direction,
                        Money amount, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.transactionId = transactionId;
        this.accountId = accountId;
        this.direction = direction;
        this.amountMinor = amount.minorUnits();
        this.currency = amount.currencyCode();
        this.createdAt = createdAt;
    }

    public static LedgerEntry debit(UUID transactionId, UUID accountId, Money amount, Instant at) {
        return new LedgerEntry(transactionId, accountId, LedgerDirection.DEBIT, amount, at);
    }

    public static LedgerEntry credit(UUID transactionId, UUID accountId, Money amount, Instant at) {
        return new LedgerEntry(transactionId, accountId, LedgerDirection.CREDIT, amount, at);
    }

    /** Signed contribution of this entry to its account's balance (CREDIT +, DEBIT -). */
    public long signedAmount() {
        return direction == LedgerDirection.CREDIT ? amountMinor : -amountMinor;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public LedgerDirection getDirection() {
        return direction;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
