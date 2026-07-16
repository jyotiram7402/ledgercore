package com.ledgercore.wallet.web;

import com.ledgercore.wallet.service.ReconciliationService;
import com.ledgercore.wallet.service.dto.ReconciliationResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ledger")
public class LedgerController {

    private final ReconciliationService reconciliationService;

    public LedgerController(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    /**
     * Admin endpoint proving ledger integrity. (Role-based access is enforced in
     * Phase 4; for now it is open for demonstration.)
     */
    @GetMapping("/reconciliation")
    public ReconciliationResult reconcile() {
        return reconciliationService.reconcile();
    }
}
