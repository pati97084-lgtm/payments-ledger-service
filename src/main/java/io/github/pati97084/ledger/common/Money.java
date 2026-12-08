package io.github.pati97084.ledger.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Currency;
import java.util.Locale;

/**
 * Validation and normalisation of monetary amounts and currency codes.
 * Amounts are stored with two decimal places; currencies with fewer minor
 * units (such as JPY) are validated against their own precision.
 */
public final class Money {

    public static final int STORAGE_SCALE = 2;
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(STORAGE_SCALE);

    private Money() {
    }

    /** Upper-cases and validates an ISO 4217 code against the supported list. */
    public static String currency(String code, Collection<String> supported) {
        if (code == null || code.isBlank()) {
            throw new BusinessRuleException("currency is required");
        }
        String normalized = code.strip().toUpperCase(Locale.ROOT);
        try {
            Currency.getInstance(normalized);
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Unknown currency " + normalized);
        }
        if (!supported.contains(normalized)) {
            throw new BusinessRuleException("Currency " + normalized + " is not supported");
        }
        return normalized;
    }

    /**
     * Checks that {@code amount} is positive and has no more decimals than the
     * currency allows, and returns it at storage scale.
     */
    public static BigDecimal positiveAmount(BigDecimal amount, String currency) {
        if (amount == null) {
            throw new BusinessRuleException("amount is required");
        }
        if (amount.signum() <= 0) {
            throw new BusinessRuleException("amount must be greater than zero");
        }
        int digits = Currency.getInstance(currency).getDefaultFractionDigits();
        if (amount.stripTrailingZeros().scale() > digits) {
            throw new BusinessRuleException(currency + " amounts allow at most " + digits + " decimal places");
        }
        return amount.setScale(STORAGE_SCALE, RoundingMode.UNNECESSARY);
    }
}
