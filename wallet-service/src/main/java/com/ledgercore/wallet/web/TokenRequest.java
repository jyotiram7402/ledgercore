package com.ledgercore.wallet.web;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

/**
 * Demo token request. {@code username} becomes the JWT subject (and the wallet
 * owner id). {@code roles} defaults to [USER] when omitted; pass ["ADMIN"] (or
 * both) for admin operations.
 */
public record TokenRequest(
        @NotBlank(message = "username is required")
        String username,
        List<String> roles
) {
    public List<String> rolesOrDefault() {
        return (roles == null || roles.isEmpty()) ? List.of("USER") : roles;
    }
}
