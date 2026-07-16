package com.ledgercore.wallet.domain;

import com.ledgercore.common.domain.TransactionStatus;
import com.ledgercore.common.domain.TransactionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One row per money-moving operation. Its {@link TransactionStatus} moves
 * PENDING -> COMPLETED (or FAILED), and later REVERSED if compensated. The
 * ledger entries carrying the actual postings reference this transaction's id.
 */
@Entity
@Table(name = "transaction")
public class Transaction {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** Client-supplied idempotency key; unique when present (DB-level dedup safety net). */
    @Column(name = "reference", updatable = false)
    private String reference;

    /** Optional free-text business reference supplied by the client; not unique. */
    @Column(name = "memo", updatable = false)
    private String memo;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16, updatable = false)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TransactionStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Transaction() {
        // for JPA
    }

    private Transaction(UUID id, String reference, String memo, TransactionType type,
                        TransactionStatus status, Instant createdAt) {
        this.id = id;
        this.reference = reference;
        this.memo = memo;
        this.type = type;
        this.status = status;
        this.createdAt = createdAt;
    }

    /**
     * Create a completed transaction (single-node path applies it atomically).
     *
     * @param type      the transaction type
     * @param reference the client idempotency key (unique dedup safety net)
     * @param memo      optional free-text business reference
     */
    public static Transaction completed(TransactionType type, String reference, String memo) {
        return new Transaction(UUID.randomUUID(), reference, memo, type,
                TransactionStatus.COMPLETED, Instant.now());
    }

    public void markReversed() {
        this.status = TransactionStatus.REVERSED;
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public String getMemo() {
        return memo;
    }

    public TransactionType getType() {
        return type;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
