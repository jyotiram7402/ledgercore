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
 * Transactional outbox row.
 *
 * <p>Written in the <b>same DB transaction</b> as the state change it describes,
 * so the state change and the intent-to-publish are atomic: there can be no
 * "changed the balance but lost the event" nor "published an event for a change
 * that rolled back". A separate relay ({@code OutboxRelay}) publishes NEW rows
 * to Kafka and marks them PUBLISHED — at-least-once delivery, made safe by
 * idempotent consumers.
 */
@Entity
@Table(name = "outbox")
public class OutboxEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "aggregate_type", nullable = false, updatable = false, length = 64)
    private String aggregateType;

    /** Kafka partition key — an account id — for per-account ordering. */
    @Column(name = "aggregate_id", nullable = false, updatable = false, length = 64)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, updatable = false, length = 64)
    private String eventType;

    @Column(name = "topic", nullable = false, updatable = false, length = 128)
    private String topic;

    /** The fully-formed {@code EventEnvelope} JSON to publish. */
    @Column(name = "payload", nullable = false, updatable = false, columnDefinition = "text")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private OutboxStatus status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxEvent() {
        // for JPA
    }

    private OutboxEvent(String aggregateType, String aggregateId, String eventType,
                        String topic, String payload) {
        this.id = UUID.randomUUID();
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.topic = topic;
        this.payload = payload;
        this.status = OutboxStatus.NEW;
        this.attempts = 0;
        this.createdAt = Instant.now();
    }

    public static OutboxEvent of(String aggregateType, String aggregateId, String eventType,
                                 String topic, String payload) {
        return new OutboxEvent(aggregateType, aggregateId, eventType, topic, payload);
    }

    public void markPublished() {
        this.status = OutboxStatus.PUBLISHED;
        this.publishedAt = Instant.now();
    }

    public void recordFailure(String error) {
        this.attempts += 1;
        this.lastError = error;
    }

    public UUID getId() {
        return id;
    }

    public String getAggregateType() {
        return aggregateType;
    }

    public String getAggregateId() {
        return aggregateId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getTopic() {
        return topic;
    }

    public String getPayload() {
        return payload;
    }

    public OutboxStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }
}
