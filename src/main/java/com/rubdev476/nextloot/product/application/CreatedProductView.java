package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductCategory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Immutable response DTO (Java {@code record}) returned by {@code POST /api/v1/products}.
 * Contains strictly the newly created product's own data without embedding the creator's
 * full seller profile object.
 *
 * @param id           product public UUID.
 * @param name         listing title.
 * @param description  hardware specifications and condition.
 * @param price        positive USD price with 2 decimal places.
 * @param location     seller location.
 * @param imageUrl     product image HTTPS URL.
 * @param category     hardware category.
 * @param availability availability state ({@code DISPONIBLE}, {@code AGOTADO}, {@code PROXIMAMENTE}).
 * @param version      initial optimistic locking version number.
 * @param createdAt    publication timestamp.
 * @param updatedAt    last modification timestamp.
 */
public record CreatedProductView(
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
     * Static Factory Method projecting a domain {@link Product} into a {@link CreatedProductView}.
     *
     * @param product newly persisted product domain aggregate.
     * @return immutable {@link CreatedProductView}.
     */
    public static CreatedProductView from(Product product) {
        return new CreatedProductView(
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
