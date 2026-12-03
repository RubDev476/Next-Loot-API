package com.rubdev476.nextloot.product.domain;

import com.rubdev476.nextloot.shared.domain.BadRequestException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Immutable DDD Value Object (Java {@code record}) representing a strictly positive
 * monetary product price in USD with fixed 2-decimal precision matching PostgreSQL
 * {@code NUMERIC(12, 2)}.
 *
 * @param amount strictly positive monetary value scaled to 2 decimal places.
 */
public record Money(BigDecimal amount) {

    /** Upper bound matching PostgreSQL {@code NUMERIC(12, 2)}. */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");

    /**
     * Compact constructor enforcing non-null, strictly positive value and 2-decimal scale normalization.
     */
    public Money {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("El precio del producto debe ser mayor a 0");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new BadRequestException("El precio excede el límite máximo permitido");
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Static Factory Method creating a {@link Money} Value Object from a {@link BigDecimal}.
     *
     * @param amount raw monetary amount.
     * @return validated {@link Money} instance.
     */
    public static Money of(BigDecimal amount) {
        return new Money(amount);
    }
}
