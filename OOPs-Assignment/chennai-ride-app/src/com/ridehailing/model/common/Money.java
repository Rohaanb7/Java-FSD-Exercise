package com.ridehailing.model.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Objects;

public final class Money implements Comparable<Money> {
    public static final Money ZERO = new Money(BigDecimal.ZERO);

    private final BigDecimal amount;

    private Money(BigDecimal amount) {
        Objects.requireNonNull(amount, "Money amount cannot be null");
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_UP);
        if (scaled.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Money cannot be negative: " + scaled);
        }
        this.amount = scaled;
    }

    public static Money of(long rupees) {
        if (rupees < 0) {
            throw new IllegalArgumentException("Money cannot be negative: " + rupees);
        }
        return new Money(BigDecimal.valueOf(rupees));
    }

    public static Money of(String rupees) {
        if (rupees == null || rupees.isBlank()) {
            throw new IllegalArgumentException("Money text cannot be blank");
        }
        return new Money(new BigDecimal(rupees.trim()));
    }

    public static Money of(BigDecimal rupees) {
        return new Money(rupees);
    }

    public Money plus(Money other) {
        Objects.requireNonNull(other, "Other money cannot be null");
        return new Money(this.amount.add(other.amount));
    }

    public Money minus(Money other) {
        Objects.requireNonNull(other, "Other money cannot be null");
        BigDecimal result = this.amount.subtract(other.amount);
        if (result.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Resulting money cannot be negative: " + result);
        }
        return new Money(result);
    }

    public Money times(double factor) {
        if (Double.isNaN(factor) || Double.isInfinite(factor) || factor < 0) {
            throw new IllegalArgumentException("Factor must be finite and non-negative: " + factor);
        }
        return new Money(this.amount.multiply(BigDecimal.valueOf(factor)));
    }

    public Money times(BigDecimal factor) {
        Objects.requireNonNull(factor, "Factor cannot be null");
        if (factor.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Factor cannot be negative: " + factor);
        }
        return new Money(this.amount.multiply(factor));
    }

    public Money percent(int pct) {
        if (pct < 0) {
            throw new IllegalArgumentException("Percentage cannot be negative: " + pct);
        }
        BigDecimal calculated = this.amount
                .multiply(BigDecimal.valueOf(pct))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return new Money(calculated);
    }

    public boolean isGreaterThan(Money other) {
        Objects.requireNonNull(other, "Other money cannot be null");
        return this.amount.compareTo(other.amount) > 0;
    }

    public boolean isLessThan(Money other) {
        Objects.requireNonNull(other, "Other money cannot be null");
        return this.amount.compareTo(other.amount) < 0;
    }

    public boolean isZero() {
        return this.amount.compareTo(BigDecimal.ZERO) == 0;
    }

    public static Money max(Money a, Money b) {
        Objects.requireNonNull(a, "First money cannot be null");
        Objects.requireNonNull(b, "Second money cannot be null");
        return a.amount.compareTo(b.amount) >= 0 ? a : b;
    }

    public static Money min(Money a, Money b) {
        Objects.requireNonNull(a, "First money cannot be null");
        Objects.requireNonNull(b, "Second money cannot be null");
        return a.amount.compareTo(b.amount) <= 0 ? a : b;
    }

    public BigDecimal asBigDecimal() {
        return amount;
    }

    @Override
    public int compareTo(Money other) {
        return this.amount.compareTo(other.amount);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Money money)) return false;
        return this.amount.compareTo(money.amount) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount.stripTrailingZeros());
    }

    @Override
    public String toString() {
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return "\u20B9" + df.format(amount);
    }
}
