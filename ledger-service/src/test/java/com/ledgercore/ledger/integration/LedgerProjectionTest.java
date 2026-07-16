package com.ledgercore.ledger.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercore.common.event.EventEnvelope;
import com.ledgercore.common.event.EventType;
import com.ledgercore.common.event.TransferCompletedEvent;
import com.ledgercore.common.event.TransferReversedEvent;
import com.ledgercore.ledger.repository.LedgerEntryRepository;
import com.ledgercore.ledger.service.LedgerProjectionService;
import com.ledgercore.ledger.service.ReconciliationService;
import com.ledgercore.ledger.service.dto.ReconciliationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the event-driven ledger projection is idempotent and writes balanced
 * double-entry — the consumer-side guarantee for at-least-once delivery.
 */
class LedgerProjectionTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private LedgerProjectionService projectionService;
    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;
    @Autowired
    private ReconciliationService reconciliationService;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("a TransferCompleted event writes exactly one balanced DEBIT/CREDIT pair, even if redelivered")
    void completedEventIsIdempotentAndBalanced() throws Exception {
        UUID txId = UUID.randomUUID();
        UUID from = UUID.randomUUID();
        UUID to = UUID.randomUUID();
        EventEnvelope envelope = completedEnvelope(txId, from, to, 2500);

        // Deliver the SAME event three times (at-least-once redelivery).
        projectionService.process(envelope);
        projectionService.process(envelope);
        projectionService.process(envelope);

        var entries = ledgerEntryRepository.findByTransactionIdOrderByCreatedAt(txId);
        assertThat(entries).hasSize(2);
        assertThat(entries).anyMatch(e -> e.getAccountId().equals(from));
        assertThat(entries).anyMatch(e -> e.getAccountId().equals(to));

        ReconciliationResult recon = reconciliationService.reconcile();
        assertThat(recon.balanced()).isTrue();
        assertThat(recon.totalDebitsMinor()).isEqualTo(recon.totalCreditsMinor()).isEqualTo(2500);
    }

    @Test
    @DisplayName("a TransferReversed event writes the reversing pair and keeps the ledger balanced")
    void reversedEventWritesReversingPair() throws Exception {
        UUID txId = UUID.randomUUID();
        UUID from = UUID.randomUUID();
        UUID to = UUID.randomUUID();
        projectionService.process(completedEnvelope(txId, from, to, 1000));

        UUID reversalTxId = UUID.randomUUID();
        TransferReversedEvent reversed = new TransferReversedEvent(reversalTxId, txId, "TRANSFER",
                from, to, 1000, "USD", Instant.now());
        EventEnvelope envelope = new EventEnvelope(UUID.randomUUID(), EventType.TRANSFER_REVERSED,
                "Transaction", from.toString(), Instant.now(), objectMapper.writeValueAsString(reversed));

        projectionService.process(envelope);
        projectionService.process(envelope); // redelivery is a no-op

        assertThat(ledgerEntryRepository.findByTransactionIdOrderByCreatedAt(reversalTxId)).hasSize(2);

        ReconciliationResult recon = reconciliationService.reconcile();
        assertThat(recon.balanced()).isTrue();
        // Original + reversal net to zero across all accounts.
        assertThat(recon.totalDebitsMinor()).isEqualTo(recon.totalCreditsMinor()).isEqualTo(2000);
    }

    @Test
    @DisplayName("non-ledger events are acknowledged and ignored")
    void ignoresNonLedgerEvents() {
        EventEnvelope envelope = new EventEnvelope(UUID.randomUUID(), EventType.AMOUNT_DEBITED,
                "Transaction", UUID.randomUUID().toString(), Instant.now(), "{}");
        projectionService.process(envelope); // must not throw
        assertThat(reconciliationService.reconcile().balanced()).isTrue();
    }

    private EventEnvelope completedEnvelope(UUID txId, UUID from, UUID to, long minor) throws Exception {
        TransferCompletedEvent event = new TransferCompletedEvent(
                txId, "TRANSFER", from, to, minor, "USD", Instant.now());
        return new EventEnvelope(UUID.randomUUID(), EventType.TRANSFER_COMPLETED,
                "Transaction", from.toString(), Instant.now(), objectMapper.writeValueAsString(event));
    }
}
