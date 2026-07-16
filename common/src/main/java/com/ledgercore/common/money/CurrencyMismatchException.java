package com.ledgercore.common.money;

import java.util.Currency;

/**
 * Thrown when an arithmetic or comparison operation is attempted between two
 * {@link Money} values of different currencies. Cross-currency arithmetic is a
 * programming error in this system: conversions must go through an explicit FX
 * step, never through silent mixing.
 */
public class CurrencyMismatchException extends RuntimeException {

    public CurrencyMismatchException(Currency expected, Currency actual) {
        super("Currency mismatch: expected " + expected.getCurrencyCode()
                + " but got " + actual.getCurrencyCode());
    }
}
