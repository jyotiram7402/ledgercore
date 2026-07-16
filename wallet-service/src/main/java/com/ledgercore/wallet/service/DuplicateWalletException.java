package com.ledgercore.wallet.service;

/** Thrown when a wallet already exists for the given (owner, currency, type). */
public class DuplicateWalletException extends RuntimeException {

    public DuplicateWalletException(String ownerId, String currency) {
        super("Wallet already exists for owner " + ownerId + " in currency " + currency);
    }
}
