package com.ledgercore.wallet.service;

import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.wallet.repository.AccountRepository;
import com.ledgercore.wallet.repository.LedgerEntryRepository;
import com.ledgercore.wallet.service.dto.ReconciliationResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Proves the ledger is internally consistent: total debits equal total credits,
 * the signed sum of all balances is zero (closed system), and every account's
 * materialized balance matches the sum of its ledger entries.
 */
@Service
public class ReconciliationService {

    private final LedgerEntryRepository ledgerEntryRepository;
    private final AccountRepository accountRepository;

    public ReconciliationService(LedgerEntryRepository ledgerEntryRepository,
                                 AccountRepository accountRepository) {
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public ReconciliationResult reconcile() {
        long totalDebits = ledgerEntryRepository.sumByDirection(LedgerDirection.DEBIT);
        long totalCredits = ledgerEntryRepository.sumByDirection(LedgerDirection.CREDIT);
        long sumBalances = accountRepository.sumAllBalances();
        List<UUID> mismatches = accountRepository.findAccountsWithBalanceMismatch();

        boolean balanced = totalDebits == totalCredits
                && sumBalances == 0L
                && mismatches.isEmpty();

        return new ReconciliationResult(balanced, totalDebits, totalCredits, sumBalances, mismatches);
    }
}
