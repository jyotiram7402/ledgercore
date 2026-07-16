package com.ledgercore.wallet.integration;

import com.ledgercore.common.domain.AccountType;
import com.ledgercore.common.event.EventType;
import com.ledgercore.common.money.Money;
import com.ledgercore.wallet.domain.Account;
import com.ledgercore.wallet.domain.OutboxEvent;
import com.ledgercore.wallet.domain.OutboxStatus;
import com.ledgercore.wallet.repository.OutboxRepository;
import com.ledgercore.wallet.service.TransferService;
import com.ledgercore.wallet.service.WalletService;
import com.ledgercore.wallet.service.dto.TransferResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the transactional outbox is populated in the same transaction as the
 * money movement: a committed transfer always leaves the events to publish.
 */
class TransferOutboxTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private WalletService walletService;
    @Autowired
    private TransferService transferService;
    @Autowired
    private OutboxRepository outboxRepository;

    @Test
    @DisplayName("a transfer enqueues the full event set, then a reversal enqueues TransferReversed")
    void transferAndReversalWriteOutbox() {
        Account from = newWallet();
        Account to = newWallet();
        transferService.deposit("dep-" + from.getId(), from.getId(),
                Money.ofMinor(5000, "USD"), "seed");

        TransferResult transfer = transferService.transfer("tr-" + UUID.randomUUID(),
                from.getId(), to.getId(), Money.ofMinor(2000, "USD"), "rent");

        // The transfer produced its four domain events, all still NEW (relay off in tests).
        assertThat(payloadsFor(EventType.TRANSFER_INITIATED, transfer.transactionId())).isNotEmpty();
        assertThat(payloadsFor(EventType.AMOUNT_DEBITED, transfer.transactionId())).isNotEmpty();
        assertThat(payloadsFor(EventType.AMOUNT_CREDITED, transfer.transactionId())).isNotEmpty();
        assertThat(payloadsFor(EventType.TRANSFER_COMPLETED, transfer.transactionId())).isNotEmpty();
        assertThat(outboxRepository.findAll())
                .allMatch(e -> e.getStatus() == OutboxStatus.NEW);

        TransferResult reversal = transferService.reverseTransfer(transfer.transactionId());
        assertThat(payloadsFor(EventType.TRANSFER_REVERSED, reversal.transactionId())).isNotEmpty();
    }

    private List<OutboxEvent> payloadsFor(String eventType, UUID transactionId) {
        return outboxRepository.findAll().stream()
                .filter(e -> e.getEventType().equals(eventType))
                .filter(e -> e.getPayload().contains(transactionId.toString()))
                .toList();
    }

    private Account newWallet() {
        return walletService.createWallet("owner-" + UUID.randomUUID(), "USD", AccountType.USER);
    }
}
