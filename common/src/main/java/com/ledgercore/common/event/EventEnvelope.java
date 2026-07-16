package com.ledgercore.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Self-describing wrapper around a domain event as it travels over Kafka and
 * lives in the outbox.
 *
 * <p>The {@code payload} is the JSON of the concrete event record (e.g.
 * {@link TransferCompletedEvent}); the consumer selects how to deserialize it
 * using {@code eventType}. {@code eventId} is the idempotency key: a consumer
 * that has already processed an {@code eventId} skips redeliveries.
 *
 * @param eventId       unique id of this event (consumer idempotency key)
 * @param eventType     one of {@link EventType}
 * @param aggregateType the aggregate that produced it (e.g. "Transaction")
 * @param aggregateId   partition key (an account id) — guarantees per-account ordering
 * @param occurredAt    when the event was produced
 * @param payload       JSON of the concrete event record
 */
public record EventEnvelope(
        UUID eventId,
        String eventType,
        String aggregateType,
        String aggregateId,
        Instant occurredAt,
        String payload
) {
}
