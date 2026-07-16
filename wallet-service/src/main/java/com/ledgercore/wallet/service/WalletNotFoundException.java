package com.ledgercore.wallet.service;

import java.util.UUID;

/** Thrown when a wallet id does not resolve to an existing account. */
public class WalletNotFoundException extends RuntimeException {

    public WalletNotFoundException(UUID id) {
        super("Wallet not found: " + id);
    }
}
