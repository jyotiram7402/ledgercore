package com.ledgercore.wallet.integration;

import com.ledgercore.common.domain.AccountType;
import com.ledgercore.common.money.Money;
import com.ledgercore.wallet.domain.Account;
import com.ledgercore.wallet.repository.AccountRepository;
import com.ledgercore.wallet.service.InsufficientFundsException;
import com.ledgercore.wallet.service.ReconciliationService;
import com.ledgercore.wallet.service.TransferService;
import com.ledgercore.wallet.service.WalletService;
import com.ledgercore.wallet.service.dto.ReconciliationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * THE crown-jewel test: proves that concurrent debits on the same wallet can
 * never double-spend or drive the balance negative.
 *
 * <p>Setup: a wallet is funded with exactly enough for {@code EXPECTED_SUCCESSES}
 * withdrawals. Then far more threads than that each try to withdraw the same
 * amount simultaneously. Correct behaviour: exactly {@code EXPECTED_SUCCESSES}
 * succeed, the rest fail with insufficient funds, the balance lands on zero (and
 * was never negative), and the ledger stays perfectly balanced.
 */
class ConcurrentDebitNoDoubleSpendTest extends AbstractPostgresIntegrationTest {

    private static final int THREADS = 30;
    private static final long WITHDRAW_MINOR = 100;     // 1.00
    private static final int EXPECTED_SUCCESSES = 10;
    private static final long INITIAL_MINOR = WITHDRAW_MINOR * EXPECTED_SUCCESSES; // 1000

    @Autowired
    private WalletService walletService;
    @Autowired
    private TransferService transferService;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private ReconciliationService reconciliationService;

    @Test
    @DisplayName("concurrent withdrawals never overdraw the wallet or unbalance the ledger")
    void concurrentWithdrawalsAreSafe() throws Exception {
        Account wallet = walletService.createWallet(
                "owner-" + UUID.randomUUID(), "USD", AccountType.USER);
        UUID walletId = wallet.getId();

        // Fund the wallet with exactly EXPECTED_SUCCESSES withdrawals' worth.
        transferService.deposit("seed-" + walletId, walletId,
                Money.ofMinor(INITIAL_MINOR, "USD"), "seed");

        AtomicInteger successes = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();
        AtomicInteger unexpected = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < THREADS; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                try {
                    startGate.await(); // release all threads at once for maximum contention
                    transferService.withdraw("wd-" + walletId + "-" + idx, walletId,
                            Money.ofMinor(WITHDRAW_MINOR, "USD"), "concurrent-withdraw");
                    successes.incrementAndGet();
                } catch (InsufficientFundsException e) {
                    insufficient.incrementAndGet();
                } catch (Exception e) {
                    unexpected.incrementAndGet();
                }
            }));
        }

        startGate.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        // Exactly the affordable number of withdrawals succeeded; no surprises.
        assertThat(unexpected.get()).as("no unexpected errors").isZero();
        assertThat(successes.get()).as("successful withdrawals").isEqualTo(EXPECTED_SUCCESSES);
        assertThat(insufficient.get()).as("rejected withdrawals")
                .isEqualTo(THREADS - EXPECTED_SUCCESSES);

        // Balance landed on zero and was never allowed to go negative.
        long finalBalance = accountRepository.findById(walletId).orElseThrow().getBalanceMinor();
        assertThat(finalBalance).as("final wallet balance").isZero();

        // The ledger is balanced: debits == credits, all balances sum to zero,
        // and every materialized balance matches its ledger entries.
        ReconciliationResult recon = reconciliationService.reconcile();
        assertThat(recon.balanced()).as("ledger balanced: %s", recon).isTrue();
        assertThat(recon.totalDebitsMinor()).isEqualTo(recon.totalCreditsMinor());
        assertThat(recon.sumOfBalancesMinor()).isZero();
        assertThat(recon.mismatchedAccountIds()).isEmpty();
    }
}
