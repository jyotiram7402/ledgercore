package com.ledgercore.wallet.domain;

import com.ledgercore.common.domain.AccountType;
import com.ledgercore.common.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/**
 * A wallet/account and its materialized balance.
 *
 * <p>The balance is stored as integer minor units in a {@code BIGINT} column and
 * is protected by an optimistic-locking {@link Version} column (see Phase 2 for
 * the debit path that relies on it). The balance must only ever change as the
 * result of ledger entries within the same DB transaction; it is never mutated
 * ad hoc.
 */
@Entity
@Table(name = "account")
public class Account {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private String ownerId;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16, updatable = false)
    private AccountType type;

    /** Materialized balance in minor units. */
    @Column(name = "balance_minor", nullable = false)
    private long balanceMinor;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Account() {
        // for JPA
    }

    private Account(UUID id, String ownerId, String currency, AccountType type,
                    long balanceMinor, Instant now) {
        this.id = id;
        this.ownerId = ownerId;
        this.currency = currency;
        this.type = type;
        this.balanceMinor = balanceMinor;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Factory for a brand-new account with a zero opening balance. */
    public static Account open(String ownerId, String currency, AccountType type) {
        Instant now = Instant.now();
        return new Account(UUID.randomUUID(), ownerId, currency.toUpperCase(), type, 0L, now);
    }

    public Money balance() {
        return Money.ofMinor(balanceMinor, currency);
    }

    public UUID getId() {
        return id;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public String getCurrency() {
        return currency;
    }

    public AccountType getType() {
        return type;
    }

    public long getBalanceMinor() {
        return balanceMinor;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
