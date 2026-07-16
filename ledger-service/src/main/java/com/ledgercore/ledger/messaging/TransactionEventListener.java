package com.ledgercore.ledger.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercore.common.event.EventEnvelope;
import com.ledgercore.common.event.KafkaTopics;
import com.ledgercore.ledger.service.LedgerProjectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes transaction domain events and projects them into the ledger.
 *
 * <p>Deserialization or processing failures propagate so the configured
 * {@link org.springframework.kafka.listener.DefaultErrorHandler} can retry and,
 * on exhaustion, route the record to the dead-letter topic. Duplicate deliveries
 * are made harmless by {@link LedgerProjectionService}'s idempotency.
 */
@Component
public class TransactionEventListener {

    private static final Logger log = LoggerFactory.getLogger(TransactionEventListener.class);

    private final LedgerProjectionService projectionService;
    private final ObjectMapper objectMapper;

    public TransactionEventListener(LedgerProjectionService projectionService,
                                    ObjectMapper objectMapper) {
        this.projectionService = projectionService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(
            topics = KafkaTopics.TRANSACTIONS,
            groupId = "${spring.kafka.consumer.group-id:ledger-service}")
    public void onEvent(String payload) throws Exception {
        EventEnvelope envelope = objectMapper.readValue(payload, EventEnvelope.class);
        log.debug("Received event {} ({})", envelope.eventId(), envelope.eventType());
        projectionService.process(envelope);
    }
}
