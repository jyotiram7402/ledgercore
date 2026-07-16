package com.ledgercore.wallet.web;

import com.ledgercore.common.domain.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Request to create a wallet. The owner is taken from the authenticated JWT
 * (the token subject), never from the request body, so a user can only create
 * wallets for themselves.
 */
public record CreateWalletRequest(

        @NotBlank(message = "currency is required")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "currency must be a 3-letter ISO-4217 code")
        String currency,

        AccountType type
) {
    /** Defaults the account type to USER when not supplied. */
    public AccountType typeOrDefault() {
        return type != null ? type : AccountType.USER;
    }
}
