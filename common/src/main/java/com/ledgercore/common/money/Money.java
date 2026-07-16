package com.ledgercore.common.money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * Immutable monetary value object.
 *
 * <p><b>Representation decision (documented once, enforced everywhere):</b>
 * money is stored as an integer number of <em>minor units</em> (e.g. cents,
 * paise) in a {@code long}, together with an ISO-4217 currency. We never use
 * {@code double} or {@code float} for money. The database column is a
 * {@code BIGINT} holding the same minor-unit value, so there is no conversion
 * loss between the domain and the ledger.
 *
 * <p>Arithmetic is overflow-checked ({@link Math#addExact}, etc.): an operation
 * that would overflow a {@code long} throws {@link ArithmeticException} rather
 * than silently wrapping — a ledger must never "lose" money to overflow.
 *
 * <p>Instances are immutable; every operation returns a new instance.
 */
public final class Money implements Comparable<Money> {

    private final long minorUnits;
    private final Currency currency;

    private Money(long minorUnits, Currency currency) {
        this.minorUnits = minorUnits;
        this.currency = Objects.requireNonNull(currency, "currency must not be null");
    }

    // ---------------------------------------------------------------------
    // Factory methods
    // ---------------------------------------------------------------------

    /** Create from a raw minor-unit amount and an ISO-4217 currency code (e.g. "USD"). */
    public static Money ofMinor(long minorUnits, String currencyCode) {
        return new Money(minorUnits, currencyOf(currencyCode));
    }

    /** Create from a raw minor-unit amount and a {@link Currency}. */
    public static Money ofMinor(long minorUnits, Currency currency) {
        return new Money(minorUnits, currency);
    }

    /**
     * Create from a major-unit decimal amount (e.g. {@code 12.34} USD -> 1234 cents).
     * The scale of {@code major} must not exceed the currency's fraction digits;
     * otherwise this throws to avoid silently dropping sub-minor-unit precision.
     */
    public static Money ofMajor(BigDecimal major, String currencyCode) {
        Currency c = currencyOf(currencyCode);
        Objects.requireNonNull(major, "amount must not be null");
        int fractionDigits = c.getDefaultFractionDigits();
        // Reject amounts with more precision than the currency supports.
        BigDecimal scaled = major.setScale(fractionDigits, RoundingMode.UNNECESSARY);
        long minor = scaled.movePointRight(fractionDigits).longValueExact();
        return new Money(minor, c);
    }

    /** A zero amount in the given currency. */
    public static Money zero(String currencyCode) {
        return new Money(0L, currencyOf(currencyCode));
    }

    /** A zero amount in the given currency. */
    public static Money zero(Currency currency) {
        return new Money(0L, currency);
    }

    // ---------------------------------------------------------------------
    // Arithmetic (overflow-checked, currency-checked)
    // ---------------------------------------------------------------------

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(this.minorUnits, other.minorUnits), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(this.minorUnits, other.minorUnits), currency);
    }

    /** Multiply by an integer factor (e.g. quantity), overflow-checked. */
    public Money times(long factor) {
        return new Money(Math.multiplyExact(this.minorUnits, factor), currency);
    }

    public Money negate() {
        return new Money(Math.negateExact(this.minorUnits), currency);
    }

    public Money abs() {
        return minorUnits < 0 ? negate() : this;
    }

    // ---------------------------------------------------------------------
    // Predicates
    // ---------------------------------------------------------------------

    public boolean isZero() {
        return minorUnits == 0L;
    }

    public boolean isPositive() {
        return minorUnits > 0L;
    }

    public boolean isNegative() {
        return minorUnits < 0L;
    }

    public boolean isGreaterThanOrEqualTo(Money other) {
        requireSameCurrency(other);
        return this.minorUnits >= other.minorUnits;
    }

    public boolean isLessThan(Money other) {
        requireSameCurrency(other);
        return this.minorUnits < other.minorUnits;
    }

    // ---------------------------------------------------------------------
    // Accessors / conversions
    // ---------------------------------------------------------------------

    public long minorUnits() {
        return minorUnits;
    }

    public Currency currency() {
        return currency;
    }

    public String currencyCode() {
        return currency.getCurrencyCode();
    }

    /** The value expressed in major units as a {@link BigDecimal} (e.g. 1234 cents -> 12.34). */
    public BigDecimal toMajorAmount() {
        return BigDecimal.valueOf(minorUnits, currency.getDefaultFractionDigits());
    }

    // ---------------------------------------------------------------------
    // Object contract
    // ---------------------------------------------------------------------

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return Long.compare(this.minorUnits, other.minorUnits);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Money money)) {
            return false;
        }
        return minorUnits == money.minorUnits && currency.equals(money.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(minorUnits, currency);
    }

    @Override
    public String toString() {
        return currency.getCurrencyCode() + " " + toMajorAmount().toPlainString();
    }

    // ---------------------------------------------------------------------
    // Internals
    // ---------------------------------------------------------------------

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other amount must not be null");
        if (!this.currency.equals(other.currency)) {
            throw new CurrencyMismatchException(this.currency, other.currency);
        }
    }

    private static Currency currencyOf(String code) {
        Objects.requireNonNull(code, "currency code must not be null");
        try {
            return Currency.getInstance(code);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown ISO-4217 currency code: " + code, ex);
        }
    }
}
