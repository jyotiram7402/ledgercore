package com.ledgercore.wallet.service;

import com.ledgercore.common.domain.TransactionStatus;

import java.util.UUID;

/** Thrown when a transaction cannot be reversed (e.g. it is not COMPLETED). */
public class ReversalNotAllowedException extends RuntimeException {

    public ReversalNotAllowedException(UUID transactionId, TransactionStatus status) {
        super("Transaction " + transactionId + " cannot be reversed (status " + status + ")");
    }
}
