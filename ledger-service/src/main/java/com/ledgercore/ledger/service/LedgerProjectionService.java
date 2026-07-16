package com.ledgercore.ledger.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.common.event.EventEnvelope;
import com.ledgercore.common.event.EventType;
import com.ledgercore.common.event.TransferCompletedEvent;
import com.ledgercore.common.event.TransferReversedEvent;
import com.ledgercore.ledger.domain.LedgerEntry;
import com.ledgercore.ledger.domain.ProcessedEvent;
import com.ledgercore.ledger.repository.LedgerEntryRepository;
import com.ledgercore.ledger.repository.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Applies transaction events to the immutable ledger, exactly once.
 *
 * <p>Idempotency has two layers: a {@code processed_event} row per event id
 * (skip on redelivery) and a unique constraint on
 * {@code (transaction_id, account_id, direction)}. Both the ledger writes and
 * the processed-event marker commit in one transaction, so a partial apply is
 * impossible. Only the terminal, balanced events drive the ledger:
 * {@code TransferCompleted} (writes DEBIT+CREDIT) and {@code TransferReversed}
 * (writes the reversing pair). Other event types are acknowledged and ignored.
 */
@Service
public class LedgerProjectionService {

    private static final Logger log = LoggerFactory.getLogger(LedgerProjectionService.class);

    private final LedgerEntryRepository ledgerEntryRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final ObjectMapper objectMapper;

    public LedgerProjectionService(LedgerEntryRepository ledgerEntryRepository,
                                   ProcessedEventRepository processedEventRepository,
                                   ObjectMapper objectMapper) {
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.processedEventRepository = processedEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void process(EventEnvelope envelope) {
        if (processedEventRepository.existsByEventId(envelope.eventId())) {
            log.debug("Skipping already-processed event {} ({})",
                    envelope.eventId(), envelope.eventType());
            return;
        }

        switch (envelope.eventType()) {
            case EventType.TRANSFER_COMPLETED -> applyCompleted(read(envelope, TransferCompletedEvent.class));
            case EventType.TRANSFER_REVERSED -> applyReversed(read(envelope, TransferReversedEvent.class));
            default -> log.debug("Ignoring non-ledger event {} ({})",
                    envelope.eventId(), envelope.eventType());
        }

        processedEventRepository.save(new ProcessedEvent(envelope.eventId(), envelope.eventType()));
    }

    private void applyCompleted(TransferCompletedEvent e) {
        Instant at = e.occurredAt();
        ledgerEntryRepository.saveAll(List.of(
                LedgerEntry.of(e.transactionId(), e.fromAccountId(), LedgerDirection.DEBIT,
                        e.amountMinor(), e.currency(), at),
                LedgerEntry.of(e.transactionId(), e.toAccountId(), LedgerDirection.CREDIT,
                        e.amountMinor(), e.currency(), at)
        ));
        log.info("Ledger: posted {} DEBIT {} / CREDIT {} amount {} {} (tx {})",
                e.type(), e.fromAccountId(), e.toAccountId(), e.amountMinor(), e.currency(),
                e.transactionId());
    }

    private void applyReversed(TransferReversedEvent e) {
        Instant at = e.occurredAt();
        // Reverse the original: credit back the originally-debited account,
        // debit back the originally-credited account. New entries, never mutating originals.
        ledgerEntryRepository.saveAll(List.of(
                LedgerEntry.of(e.reversalTransactionId(), e.fromAccountId(), LedgerDirection.CREDIT,
                        e.amountMinor(), e.currency(), at),
                LedgerEntry.of(e.reversalTransactionId(), e.toAccountId(), LedgerDirection.DEBIT,
                        e.amountMinor(), e.currency(), at)
        ));
        log.info("Ledger: reversed original tx {} via reversal tx {} amount {} {}",
                e.originalTransactionId(), e.reversalTransactionId(), e.amountMinor(), e.currency());
    }

    private <T> T read(EventEnvelope envelope, Class<T> type) {
        try {
            return objectMapper.readValue(envelope.payload(), type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(
                    "Malformed payload for event " + envelope.eventId() + " (" + envelope.eventType() + ")", ex);
        }
    }
}
