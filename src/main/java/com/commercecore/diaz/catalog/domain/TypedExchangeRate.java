package com.commercecore.diaz.catalog.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Snapshot of a daily key and its current immutable revision. */
public record TypedExchangeRate(UUID tenantId, UUID dayId, Key key, UUID revisionId, long revisionNumber,
                                long version, BigDecimal value, UUID actorId, OffsetDateTime createdAt) {
    private static final BigDecimal SMALLEST_ROUNDING_TO_POSITIVE = new BigDecimal("0.0000005");
    private static final BigDecimal UPPER_BOUND = new BigDecimal("1000000000000");

    public enum Type { BUY, SELL, AVERAGE }

    public record Key(LocalDate rateDate, String sourceCurrency, String targetCurrency, Type type) {
        public Key {
            if (rateDate == null || type == null) throw new IllegalArgumentException("Rate date and type are required");
            CommercialMoney.currency(sourceCurrency);
            CommercialMoney.currency(targetCurrency);
            if (sourceCurrency.equals(targetCurrency)) throw new IllegalArgumentException("An exchange rate requires two currencies");
        }
    }

    public static BigDecimal normalize(BigDecimal value) {
        if (value == null || value.signum() <= 0) throw new IllegalArgumentException("Rate must be positive");
        if (value.compareTo(SMALLEST_ROUNDING_TO_POSITIVE) < 0) {
            throw new IllegalArgumentException("Rate rounds to zero");
        }
        if (value.compareTo(UPPER_BOUND) >= 0) throw new IllegalArgumentException("Rate exceeds NUMERIC(18,6)");
        BigDecimal normalized = value.setScale(6, RoundingMode.HALF_UP);
        if (normalized.precision() > 18) throw new IllegalArgumentException("Rounded rate exceeds NUMERIC(18,6)");
        return normalized;
    }
}
