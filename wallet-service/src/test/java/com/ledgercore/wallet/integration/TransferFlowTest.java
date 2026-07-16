package com.ledgercore.wallet.integration;

import com.ledgercore.common.domain.AccountType;
import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.common.domain.TransactionType;
import com.ledgercore.common.money.Money;
import com.ledgercore.wallet.domain.Account;
import com.ledgercore.wallet.domain.LedgerEntry;
import com.ledgercore.wallet.repository.AccountRepository;
import com.ledgercore.wallet.service.InsufficientFundsException;
import com.ledgercore.wallet.service.ReconciliationService;
import com.ledgercore.wallet.service.TransferService;
import com.ledgercore.wallet.service.WalletService;
import com.ledgercore.wallet.service.dto.TransferResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/** End-to-end deposit / transfer / withdraw flow against real PostgreSQL. */
class TransferFlowTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private WalletService walletService;
    @Autowired
    private TransferService transferService;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private ReconciliationService reconciliationService;

    @Test
    @DisplayName("deposit then transfer moves money and writes balanced double-entry postings")
    void depositThenTransfer() {
        Account alice = newWallet();
        Account bob = newWallet();

        transferService.deposit("dep-" + alice.getId(), alice.getId(),
                Money.ofMinor(5000, "USD"), "top-up");
        assertThat(balanceOf(alice.getId())).isEqualTo(5000);

        TransferResult result = transferService.transfer("tr-" + UUID.randomUUID(),
                alice.getId(), bob.getId(), Money.ofMinor(2000, "USD"), "rent");

        assertThat(result.type()).isEqualTo(TransactionType.TRANSFER);
        assertThat(balanceOf(alice.getId())).isEqualTo(3000);
        assertThat(balanceOf(bob.getId())).isEqualTo(2000);

        // The transfer produced exactly one DEBIT and one CREDIT of equal amount.
        List<LedgerEntry> entries = transferService.getEntries(result.transactionId());
        assertThat(entries).hasSize(2);
        long debits = entries.stream().filter(e -> e.getDirection() == LedgerDirection.DEBIT)
                .mapToLong(LedgerEntry::getAmountMinor).sum();
        long credits = entries.stream().filter(e -> e.getDirection() == LedgerDirection.CREDIT)
                .mapToLong(LedgerEntry::getAmountMinor).sum();
        assertThat(debits).isEqualTo(credits).isEqualTo(2000);

        assertThat(reconciliationService.reconcile().balanced()).isTrue();
    }

    @Test
    @DisplayName("withdrawal reduces balance and keeps the ledger balanced")
    void withdrawal() {
        Account wallet = newWallet();
        transferService.deposit("dep-" + wallet.getId(), wallet.getId(),
                Money.ofMinor(1500, "USD"), "top-up");

        transferService.withdraw("wd-" + wallet.getId(), wallet.getId(),
                Money.ofMinor(500, "USD"), "cash-out");

        assertThat(balanceOf(wallet.getId())).isEqualTo(1000);
        assertThat(reconciliationService.reconcile().balanced()).isTrue();
    }

    @Test
    @DisplayName("transfer exceeding balance is rejected and changes nothing")
    void insufficientFundsRejected() {
        Account from = newWallet();
        Account to = newWallet();
        transferService.deposit("dep-" + from.getId(), from.getId(),
                Money.ofMinor(100, "USD"), "top-up");

        assertThatExceptionOfType(InsufficientFundsException.class).isThrownBy(() ->
                transferService.transfer("tr-" + UUID.randomUUID(), from.getId(), to.getId(),
                        Money.ofMinor(999, "USD"), "too-much"));

        assertThat(balanceOf(from.getId())).isEqualTo(100);
        assertThat(balanceOf(to.getId())).isZero();
        assertThat(reconciliationService.reconcile().balanced()).isTrue();
    }

    private Account newWallet() {
        return walletService.createWallet("owner-" + UUID.randomUUID(), "USD", AccountType.USER);
    }

    private long balanceOf(UUID id) {
        return accountRepository.findById(id).orElseThrow().getBalanceMinor();
    }
}
