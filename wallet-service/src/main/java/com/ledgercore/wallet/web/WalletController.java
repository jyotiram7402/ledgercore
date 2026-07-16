package com.ledgercore.wallet.web;

import com.ledgercore.common.money.Money;
import com.ledgercore.wallet.domain.Account;
import com.ledgercore.wallet.security.SecurityUtils;
import com.ledgercore.wallet.service.TransferService;
import com.ledgercore.wallet.service.WalletService;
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
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/wallets")
@Validated
public class WalletController {

    private final WalletService walletService;
    private final TransferService transferService;

    public WalletController(WalletService walletService, TransferService transferService) {
        this.walletService = walletService;
        this.transferService = transferService;
    }

    /** The wallet owner is always the authenticated user (never taken from the body). */
    @PostMapping
    public ResponseEntity<WalletResponse> createWallet(@Valid @RequestBody CreateWalletRequest request,
                                                       UriComponentsBuilder uriBuilder) {
        Account account = walletService.createWallet(
                SecurityUtils.currentUserId(), request.currency(), request.typeOrDefault());

        URI location = uriBuilder.path("/api/v1/wallets/{id}")
                .buildAndExpand(account.getId())
                .toUri();

        return ResponseEntity.created(location).body(WalletResponse.from(account));
    }

    @GetMapping("/{id}")
    public WalletResponse getWallet(@PathVariable UUID id) {
        Account account = walletService.getWallet(id);
        SecurityUtils.requireOwnershipOrAdmin(account.getOwnerId());
        return WalletResponse.from(account);
    }

    /** Top-up: money enters the system via a SYSTEM account, crediting this wallet. */
    @PostMapping("/{id}/credit")
    public TransferResult credit(@PathVariable UUID id,
                                 @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
                                 @Valid @RequestBody AmountRequest request) {
        SecurityUtils.requireOwnershipOrAdmin(walletService.getWallet(id).getOwnerId());
        Money amount = Money.ofMajor(request.amount(), request.currency());
        return transferService.deposit(idempotencyKey, id, amount, request.reference());
    }

    /** Withdrawal: money leaves the system, debiting this wallet toward a SYSTEM account. */
    @PostMapping("/{id}/debit")
    public TransferResult debit(@PathVariable UUID id,
                                @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
                                @Valid @RequestBody AmountRequest request) {
        SecurityUtils.requireOwnershipOrAdmin(walletService.getWallet(id).getOwnerId());
        Money amount = Money.ofMajor(request.amount(), request.currency());
        return transferService.withdraw(idempotencyKey, id, amount, request.reference());
    }
}
