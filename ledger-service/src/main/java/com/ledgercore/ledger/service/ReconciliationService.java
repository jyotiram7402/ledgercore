package com.ledgercore.ledger.service;

import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.ledger.repository.LedgerEntryRepository;
import com.ledgercore.ledger.service.dto.ReconciliationResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ReconciliationService {

    private final LedgerEntryRepository ledgerEntryRepository;

    public ReconciliationService(LedgerEntryRepository ledgerEntryRepository) {
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    @Transactional(readOnly = true)
    public ReconciliationResult reconcile() {
        long totalDebits = ledgerEntryRepository.sumByDirection(LedgerDirection.DEBIT);
        long totalCredits = ledgerEntryRepository.sumByDirection(LedgerDirection.CREDIT);
        List<UUID> unbalanced = ledgerEntryRepository.findUnbalancedTransactionIds();
        boolean balanced = totalDebits == totalCredits && unbalanced.isEmpty();
        return new ReconciliationResult(balanced, totalDebits, totalCredits, unbalanced);
    }
}
