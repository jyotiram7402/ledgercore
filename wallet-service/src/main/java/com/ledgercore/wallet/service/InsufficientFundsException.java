package com.ledgercore.wallet.service;

import java.util.UUID;

/** Thrown when a debit would take a non-overdraft account below zero. */
public class InsufficientFundsException extends RuntimeException {

    public InsufficientFundsException(UUID accountId) {
        super("Insufficient funds in account " + accountId);
    }
}
