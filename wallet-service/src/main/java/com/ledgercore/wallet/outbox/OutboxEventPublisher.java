package com.ledgercore.wallet.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercore.common.event.EventEnvelope;
import com.ledgercore.common.event.KafkaTopics;
import com.ledgercore.wallet.domain.OutboxEvent;
import com.ledgercore.wallet.repository.OutboxRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Writes domain events into the outbox. Always invoked from within the same
 * transaction as the state change, so the change and the event commit together.
 */
@Component
public class OutboxEventPublisher {

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public OutboxEventPublisher(OutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Serialize {@code payload} into an {@link EventEnvelope} and enqueue it.
     *
     * @param aggregateId the Kafka partition key (an account id) for per-account ordering
     */
    public void publish(String aggregateType, UUID aggregateId, String eventType, Object payload) {
        String payloadJson = toJson(payload);
        EventEnvelope envelope = new EventEnvelope(
                UUID.randomUUID(), eventType, aggregateType,
                aggregateId.toString(), Instant.now(), payloadJson);
        String envelopeJson = toJson(envelope);

        outboxRepository.save(OutboxEvent.of(
                aggregateType, aggregateId.toString(), eventType,
                KafkaTopics.TRANSACTIONS, envelopeJson));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize outbox payload", e);
        }
    }
}
