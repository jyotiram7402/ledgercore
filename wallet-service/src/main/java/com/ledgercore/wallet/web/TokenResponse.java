package com.ledgercore.wallet.web;

public record TokenResponse(String token, String tokenType, long expiresInSeconds) {
}
