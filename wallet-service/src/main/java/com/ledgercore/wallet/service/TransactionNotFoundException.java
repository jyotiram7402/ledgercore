package com.ledgercore.wallet.service;

import java.util.UUID;

/** Thrown when a transaction id does not resolve to an existing transaction. */
public class TransactionNotFoundException extends RuntimeException {

    public TransactionNotFoundException(UUID id) {
        super("Transaction not found: " + id);
    }
}
