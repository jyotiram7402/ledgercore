package com.ledgercore.wallet.service;

/** Thrown when the authenticated user is not permitted to act on a resource (IDOR guard). */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
