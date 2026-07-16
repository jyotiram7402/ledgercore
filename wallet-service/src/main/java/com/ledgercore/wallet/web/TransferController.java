package com.ledgercore.wallet.web;

import com.ledgercore.common.money.Money;
import com.ledgercore.wallet.domain.Account;
import com.ledgercore.wallet.domain.LedgerEntry;
import com.ledgercore.wallet.domain.Transaction;
import com.ledgercore.wallet.security.SecurityUtils;
import com.ledgercore.wallet.service.ForbiddenException;
import com.ledgercore.wallet.service.TransferService;
import com.ledgercore.wallet.service.WalletService;
import com.ledgercore.wallet.service.dto.TransactionView;
import com.ledgercore.wallet.service.dto.TransferResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transfers")
@Validated
public class TransferController {

    private final TransferService transferService;
    private final WalletService walletService;

    public TransferController(TransferService transferService, WalletService walletService) {
        this.transferService = transferService;
        this.walletService = walletService;
    }

    @PostMapping
    public ResponseEntity<TransferResult> transfer(
            @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
            @Valid @RequestBody TransferRequest request,
            UriComponentsBuilder uriBuilder) {

        // IDOR: you may only move money out of a wallet you own.
        Account from = walletService.getWallet(request.fromWalletId());
        SecurityUtils.requireOwnershipOrAdmin(from.getOwnerId());

        Money amount = Money.ofMajor(request.amount(), request.currency());
        TransferResult result = transferService.transfer(
                idempotencyKey, request.fromWalletId(), request.toWalletId(), amount, request.reference());

        URI location = uriBuilder.path("/api/v1/transfers/{id}")
                .buildAndExpand(result.transactionId())
                .toUri();
        return ResponseEntity.created(location).body(result);
    }

    @GetMapping("/{id}")
    public TransactionView getTransfer(@PathVariable UUID id) {
        Transaction tx = transferService.getTransaction(id);
        List<LedgerEntry> entries = transferService.getEntries(id);
        requireInvolvedOrAdmin(entries);
        return TransactionView.of(tx, entries);
    }

    /**
     * Compensating action: reverse a completed transaction with new reversing
     * entries. Idempotent on the original transaction id. Restricted to ADMIN by
     * the security configuration.
     */
    @PostMapping("/{id}/reverse")
    public TransferResult reverse(@PathVariable UUID id) {
        return transferService.reverseTransfer(id);
    }

    /** A non-admin caller may only view a transaction that touches one of their wallets. */
    private void requireInvolvedOrAdmin(List<LedgerEntry> entries) {
        if (SecurityUtils.isAdmin()) {
            return;
        }
        String userId = SecurityUtils.currentUserId();
        boolean involved = entries.stream()
                .map(e -> walletService.getWallet(e.getAccountId()).getOwnerId())
                .anyMatch(userId::equals);
        if (!involved) {
            throw new ForbiddenException("You may only view transactions involving your own wallets");
        }
    }
}
