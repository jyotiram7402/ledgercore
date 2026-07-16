package com.ledgercore.wallet.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Body for a deposit (top-up) or withdrawal against a specific wallet. */
public record AmountRequest(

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
