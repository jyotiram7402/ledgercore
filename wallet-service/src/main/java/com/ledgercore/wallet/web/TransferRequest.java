package com.ledgercore.wallet.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Wallet-to-wallet transfer request. {@code amount} is a decimal major amount
 * (e.g. {@code 12.34}); it is bound as {@link BigDecimal} so no floating-point
 * imprecision is introduced, and converted to exact minor units server-side.
 */
public record TransferRequest(

        @NotNull(message = "fromWalletId is required")
        UUID fromWalletId,

        @NotNull(message = "toWalletId is required")
        UUID toWalletId,

        @NotNull(message = "amount is required")
        @Positive(message = "amount must be positive")
        BigDecimal amount,

        @NotNull(message = "currency is required")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "currency must be a 3-letter ISO-4217 code")
        String currency,

        @Size(max = 255, message = "reference must be at most 255 characters")
        String reference
) {
}
