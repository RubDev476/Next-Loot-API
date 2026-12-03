package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductCategory;

import java.math.BigDecimal;

/**
 * Immutable Command DTO (Java {@code record}, Command pattern) carrying partial product edits
 * into {@link UpdateProductUseCase}. Deliberately omits {@code sellerId}, {@code buyerId},
 * and {@code deletedAt} to prevent OWASP API3 Mass Assignment.
 *
 * @param name            optional updated title.
 * @param description     optional updated description.
 * @param price           optional updated positive price.
 * @param location        optional updated location.
 * @param category        optional updated hardware category.
 * @param availability    optional updated availability status.
 * @param expectedVersion optional client-known version for end-to-end optimistic locking.
 */
public record UpdateProductCommand(
        String name,
        String description,
        BigDecimal price,
        String location,
        ProductCategory category,
        ProductAvailability availability,
        Long expectedVersion
) {
}
