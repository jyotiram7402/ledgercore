package com.ledgercore.wallet.web;

import com.ledgercore.common.domain.AccountType;
import com.ledgercore.wallet.domain.Account;

import java.time.Instant;
import java.util.UUID;

/**
 * Wallet view returned to clients. Exposes both the raw minor-unit balance
 * (authoritative) and a human-readable major-unit string.
 */
public record WalletResponse(
        UUID id,
        String ownerId,
        String currency,
        AccountType type,
        long balanceMinor,
        String balance,
        long version,
        Instant createdAt,
        Instant updatedAt
) {
    public static WalletResponse from(Account account) {
        return new WalletResponse(
                account.getId(),
                account.getOwnerId(),
                account.getCurrency(),
                account.getType(),
                account.getBalanceMinor(),
                account.balance().toMajorAmount().toPlainString(),
                account.getVersion(),
                account.getCreatedAt(),
                account.getUpdatedAt()
        );
    }
}
