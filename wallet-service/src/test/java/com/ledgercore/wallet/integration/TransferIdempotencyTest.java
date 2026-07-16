package com.ledgercore.wallet.integration;

import com.ledgercore.common.domain.AccountType;
import com.ledgercore.common.money.Money;
import com.ledgercore.wallet.domain.Account;
import com.ledgercore.wallet.repository.AccountRepository;
import com.ledgercore.wallet.service.TransferService;
import com.ledgercore.wallet.service.WalletService;
import com.ledgercore.wallet.service.dto.TransferResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves that a client {@code Idempotency-Key} guarantees exactly-once
 * application — both for a sequential retry (replay of the stored result) and
 * for concurrent duplicates (only one is applied).
 */
class TransferIdempotencyTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private WalletService walletService;
    @Autowired
    private TransferService transferService;
    @Autowired
    private AccountRepository accountRepository;

    @Test
    @DisplayName("sequential retry with same key replays and applies exactly once")
    void sequentialRetryIsIdempotent() {
        Account from = newWallet();
        Account to = newWallet();
        transferService.deposit("seed-" + from.getId(), from.getId(),
                Money.ofMinor(1000, "USD"), "seed");

        String key = "idem-seq-" + UUID.randomUUID();
        TransferResult first = transferService.transfer(
                key, from.getId(), to.getId(), Money.ofMinor(100, "USD"), "ref");
        TransferResult replay = transferService.transfer(
                key, from.getId(), to.getId(), Money.ofMinor(100, "USD"), "ref");

        // Same transaction returned; the money moved only once.
        assertThat(replay.transactionId()).isEqualTo(first.transactionId());
        assertThat(balanceOf(from.getId())).isEqualTo(900);
        assertThat(balanceOf(to.getId())).isEqualTo(100);
    }

    @Test
    @DisplayName("concurrent duplicates with same key apply exactly once")
    void concurrentDuplicatesApplyOnce() throws Exception {
        Account from = newWallet();
        Account to = newWallet();
        transferService.deposit("seed-" + from.getId(), from.getId(),
                Money.ofMinor(1000, "USD"), "seed");

        int threads = 10;
        String key = "idem-conc-" + UUID.randomUUID();

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<UUID> appliedTxIds = new CopyOnWriteArrayList<>();
        var futures = new java.util.ArrayList<Future<?>>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                try {
                    startGate.await();
                    TransferResult r = transferService.transfer(
                            key, from.getId(), to.getId(), Money.ofMinor(100, "USD"), "ref");
                    appliedTxIds.add(r.transactionId());
                } catch (Exception ignored) {
                    // Losing duplicates are rejected as idempotency conflicts.
                }
            }));
        }
        startGate.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        // Whatever succeeded refers to a single transaction, and the money moved once.
        assertThat(appliedTxIds.stream().distinct().toList()).hasSize(1);
        assertThat(balanceOf(from.getId())).isEqualTo(900);
        assertThat(balanceOf(to.getId())).isEqualTo(100);
    }

    private Account newWallet() {
        return walletService.createWallet("owner-" + UUID.randomUUID(), "USD", AccountType.USER);
    }

    private long balanceOf(UUID id) {
        return accountRepository.findById(id).orElseThrow().getBalanceMinor();
    }
}
