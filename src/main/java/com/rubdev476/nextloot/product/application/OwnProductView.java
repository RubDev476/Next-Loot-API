package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductCategory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Immutable owner-scoped response DTO (Java {@code record}) returned by seller self-management
 * endpoints ({@code POST /api/v1/products}, {@code GET /api/v1/users/me/products},
 * {@code PATCH /api/v1/products/{id}}, and {@code PUT /api/v1/products/{id}/image}).
 * Contains strictly the product's own data without redundantly embedding the authenticated
 * owner's {@code seller} profile object.
 *
 * @param id           product public UUID.
 * @param name         listing title.
 * @param description  hardware specifications and condition.
 * @param price        positive USD price with 2 decimal places.
 * @param location     seller location.
 * @param imageUrl     product image HTTPS URL.
 * @param category     hardware category.
 * @param availability availability state ({@code DISPONIBLE}, {@code AGOTADO}, {@code PROXIMAMENTE}).
 * @param version      optimistic locking version number.
 * @param createdAt    publication timestamp.
 * @param updatedAt    last modification timestamp.
 */
public record OwnProductView(
        UUID id,
        String name,
        String description,
        BigDecimal price,
        String location,
        String imageUrl,
        ProductCategory category,
        ProductAvailability availability,
        long version,
        Instant createdAt,
        Instant updatedAt
) {

    /**
     * Static Factory Method projecting a domain {@link Product} into an {@link OwnProductView}.
     *
     * @param product persisted product domain aggregate.
     * @return immutable {@link OwnProductView}.
     */
    public static OwnProductView from(Product product) {
        return new OwnProductView(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice().amount(),
                product.getLocation(),
                product.getImageUrl(),
                product.getCategory(),
                product.getAvailability(),
                product.getVersion(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
