package com.ledgercore.common.money;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Money value object")
class MoneyTest {

    @Nested
    @DisplayName("construction")
    class Construction {

        @Test
        void createsFromMinorUnits() {
            Money m = Money.ofMinor(1234, "USD");
            assertThat(m.minorUnits()).isEqualTo(1234);
            assertThat(m.currencyCode()).isEqualTo("USD");
        }

        @Test
        void createsFromMajorAmount() {
            Money m = Money.ofMajor(new BigDecimal("12.34"), "USD");
            assertThat(m.minorUnits()).isEqualTo(1234);
        }

        @Test
        void majorAmountWithTooMuchPrecisionIsRejected() {
            // USD has 2 fraction digits; 12.345 cannot be represented exactly.
            assertThatThrownBy(() -> Money.ofMajor(new BigDecimal("12.345"), "USD"))
                    .isInstanceOf(ArithmeticException.class);
        }

        @Test
        void handlesZeroFractionDigitCurrency() {
            // JPY has 0 fraction digits: 500 yen == 500 minor units.
            Money m = Money.ofMajor(new BigDecimal("500"), "JPY");
            assertThat(m.minorUnits()).isEqualTo(500);
            assertThat(m.toMajorAmount()).isEqualByComparingTo("500");
        }

        @Test
        void rejectsUnknownCurrency() {
            assertThatThrownBy(() -> Money.ofMinor(1, "XXX_NOT_A_CCY"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("arithmetic")
    class Arithmetic {

        @Test
        void addsSameCurrency() {
            Money result = Money.ofMinor(1000, "USD").plus(Money.ofMinor(250, "USD"));
            assertThat(result).isEqualTo(Money.ofMinor(1250, "USD"));
        }

        @Test
        void subtractsSameCurrency() {
            Money result = Money.ofMinor(1000, "USD").minus(Money.ofMinor(250, "USD"));
            assertThat(result).isEqualTo(Money.ofMinor(750, "USD"));
        }

        @Test
        void multipliesByFactor() {
            assertThat(Money.ofMinor(100, "USD").times(3)).isEqualTo(Money.ofMinor(300, "USD"));
        }

        @Test
        void negates() {
            assertThat(Money.ofMinor(100, "USD").negate()).isEqualTo(Money.ofMinor(-100, "USD"));
        }

        @Test
        void absMakesNegativePositive() {
            assertThat(Money.ofMinor(-100, "USD").abs()).isEqualTo(Money.ofMinor(100, "USD"));
        }

        @Test
        void additionIsImmutable() {
            Money original = Money.ofMinor(1000, "USD");
            original.plus(Money.ofMinor(500, "USD"));
            assertThat(original.minorUnits()).isEqualTo(1000);
        }

        @Test
        void rejectsCrossCurrencyAddition() {
            assertThatExceptionOfType(CurrencyMismatchException.class)
                    .isThrownBy(() -> Money.ofMinor(100, "USD").plus(Money.ofMinor(100, "EUR")));
        }
    }

    @Nested
    @DisplayName("overflow safety")
    class OverflowSafety {

        @Test
        void additionOverflowThrows() {
            Money max = Money.ofMinor(Long.MAX_VALUE, "USD");
            assertThatThrownBy(() -> max.plus(Money.ofMinor(1, "USD")))
                    .isInstanceOf(ArithmeticException.class);
        }

        @Test
        void subtractionUnderflowThrows() {
            Money min = Money.ofMinor(Long.MIN_VALUE, "USD");
            assertThatThrownBy(() -> min.minus(Money.ofMinor(1, "USD")))
                    .isInstanceOf(ArithmeticException.class);
        }

        @Test
        void multiplicationOverflowThrows() {
            Money big = Money.ofMinor(Long.MAX_VALUE / 2 + 1, "USD");
            assertThatThrownBy(() -> big.times(2))
                    .isInstanceOf(ArithmeticException.class);
        }
    }

    @Nested
    @DisplayName("predicates and comparison")
    class Predicates {

        @Test
        void detectsSign() {
            assertThat(Money.ofMinor(0, "USD").isZero()).isTrue();
            assertThat(Money.ofMinor(1, "USD").isPositive()).isTrue();
            assertThat(Money.ofMinor(-1, "USD").isNegative()).isTrue();
        }

        @Test
        void comparesAmounts() {
            Money low = Money.ofMinor(100, "USD");
            Money high = Money.ofMinor(200, "USD");
            assertThat(low.isLessThan(high)).isTrue();
            assertThat(high.isGreaterThanOrEqualTo(low)).isTrue();
            assertThat(high.isGreaterThanOrEqualTo(high)).isTrue();
            assertThat(low.compareTo(high)).isNegative();
        }

        @Test
        void comparisonRejectsCrossCurrency() {
            assertThatExceptionOfType(CurrencyMismatchException.class)
                    .isThrownBy(() -> Money.ofMinor(100, "USD").compareTo(Money.ofMinor(100, "EUR")));
        }
    }

    @Nested
    @DisplayName("equality and formatting")
    class EqualityAndFormatting {

        @Test
        void equalWhenSameAmountAndCurrency() {
            assertThat(Money.ofMinor(100, "USD"))
                    .isEqualTo(Money.ofMinor(100, "USD"))
                    .hasSameHashCodeAs(Money.ofMinor(100, "USD"));
        }

        @Test
        void notEqualAcrossCurrencies() {
            assertThat(Money.ofMinor(100, "USD")).isNotEqualTo(Money.ofMinor(100, "EUR"));
        }

        @Test
        void toMajorAmountConverts() {
            assertThat(Money.ofMinor(1234, "USD").toMajorAmount()).isEqualByComparingTo("12.34");
        }

        @Test
        void toStringIncludesCurrencyAndAmount() {
            assertThat(Money.ofMinor(1234, "USD")).hasToString("USD 12.34");
        }
    }
}
