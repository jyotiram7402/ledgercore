package com.ledgercore.wallet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Stored idempotency key. The unique constraint on {@code idem_key} is the
 * concurrency guard: only one request per key can insert the reservation row;
 * a retry (or concurrent duplicate) finds the existing record and either
 * replays the stored response (COMPLETED) or is rejected as in-flight.
 *
 * <p>{@code requestHash} lets us detect a client reusing the same key for a
 * <em>different</em> request payload, which is a conflict rather than a replay.
 */
@Entity
@Table(name = "idempotency_key")
public class IdempotencyRecord {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "idem_key", nullable = false, updatable = false, length = 255)
    private String idemKey;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 128)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private IdempotencyStatus status;

    @Column(name = "response")
    private String response;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected IdempotencyRecord() {
        // for JPA
    }

    private IdempotencyRecord(String idemKey, String requestHash) {
        this.id = UUID.randomUUID();
        this.idemKey = idemKey;
        this.requestHash = requestHash;
        this.status = IdempotencyStatus.PENDING;
        this.createdAt = Instant.now();
    }

    /** A freshly reserved (PENDING) record. */
    public static IdempotencyRecord reserve(String idemKey, String requestHash) {
        return new IdempotencyRecord(idemKey, requestHash);
    }

    public void complete(String response) {
        this.status = IdempotencyStatus.COMPLETED;
        this.response = response;
    }

    public UUID getId() {
        return id;
    }

    public String getIdemKey() {
        return idemKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public IdempotencyStatus getStatus() {
        return status;
    }

    public String getResponse() {
        return response;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
