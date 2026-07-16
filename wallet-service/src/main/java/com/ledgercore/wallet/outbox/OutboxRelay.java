package com.ledgercore.wallet.outbox;

import com.ledgercore.wallet.domain.OutboxEvent;
import com.ledgercore.wallet.repository.OutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Relays outbox rows to Kafka.
 *
 * <p>On a fixed schedule it claims a batch of NEW rows ({@code FOR UPDATE SKIP
 * LOCKED}, so multiple instances don't collide), publishes each to Kafka in
 * insertion order using the aggregate id as the message key (per-account
 * ordering), and marks successfully-sent rows PUBLISHED in the same transaction.
 * A send failure leaves the row NEW to be retried on the next tick — delivery is
 * at-least-once, which is safe because the ledger-service consumer is idempotent.
 *
 * <p>(Debezium-style CDC on the outbox table is the production-grade alternative
 * to polling; polling is used here to keep the free-tier footprint minimal.)
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH_SIZE = 100;
    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final boolean relayEnabled;

    public OutboxRelay(OutboxRepository outboxRepository,
                       KafkaTemplate<String, String> kafkaTemplate,
                       @Value("${ledgercore.outbox.relay-enabled:true}") boolean relayEnabled) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.relayEnabled = relayEnabled;
    }

    @Scheduled(fixedDelayString = "${ledgercore.outbox.poll-interval-ms:1000}")
    @Transactional
    public void publishPending() {
        if (!relayEnabled) {
            return;
        }
        List<OutboxEvent> batch = outboxRepository.lockNextBatch(BATCH_SIZE);
        for (OutboxEvent event : batch) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload())
                        .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                event.markPublished();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                event.recordFailure("interrupted while publishing");
                break; // stop this tick; row stays NEW for retry
            } catch (ExecutionException | TimeoutException e) {
                log.warn("Failed to publish outbox row {} (attempt {}): {}",
                        event.getId(), event.getAttempts() + 1, e.getMessage());
                event.recordFailure(e.getMessage());
                // Leave NEW; retry next tick. Stop to preserve ordering for this key.
                break;
            }
        }
    }
}
