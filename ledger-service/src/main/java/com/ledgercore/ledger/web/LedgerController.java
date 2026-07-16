package com.ledgercore.ledger.web;

import com.ledgercore.common.domain.LedgerDirection;
import com.ledgercore.ledger.domain.LedgerEntry;
import com.ledgercore.ledger.repository.LedgerEntryRepository;
import com.ledgercore.ledger.service.ReconciliationService;
import com.ledgercore.ledger.service.dto.ReconciliationResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ledger")
public class LedgerController {

    private final ReconciliationService reconciliationService;
    private final LedgerEntryRepository ledgerEntryRepository;

    public LedgerController(ReconciliationService reconciliationService,
                            LedgerEntryRepository ledgerEntryRepository) {
        this.reconciliationService = reconciliationService;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    /** Proves the authoritative ledger is internally balanced. */
    @GetMapping("/reconciliation")
    public ReconciliationResult reconcile() {
        return reconciliationService.reconcile();
    }

    /** The immutable postings recorded for a transaction. */
    @GetMapping("/transactions/{id}/entries")
    public List<EntryView> entries(@PathVariable UUID id) {
        return ledgerEntryRepository.findByTransactionIdOrderByCreatedAt(id).stream()
                .map(EntryView::from)
                .toList();
    }

    public record EntryView(UUID accountId, LedgerDirection direction, long amountMinor,
                            String currency, Instant createdAt) {
        static EntryView from(LedgerEntry e) {
            return new EntryView(e.getAccountId(), e.getDirection(), e.getAmountMinor(),
                    e.getCurrency(), e.getCreatedAt());
        }
    }
}
