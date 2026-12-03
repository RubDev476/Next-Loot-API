package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductCategory;
import com.rubdev476.nextloot.user.domain.User;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Immutable read-model DTO (Java {@code record}) representing a marketplace product listing
 * enriched with its seller summary. Includes {@code version} so clients can support
 * optimistic locking checks during concurrent edits.
 *
 * @param id           product public UUID.
 * @param name         listing title.
 * @param description  hardware details and condition.
 * @param price        positive USD price with 2 decimal places.
 * @param location     seller location.
 * @param imageUrl     product image HTTPS URL.
 * @param category     hardware category.
 * @param availability availability state ({@code DISPONIBLE}, {@code AGOTADO}, {@code PROXIMAMENTE}).
 * @param version      optimistic locking version number.
 * @param buyerId      UUID of the buyer once atomically purchased (null while unsold).
 * @param seller       public seller summary.
 * @param createdAt    publication timestamp.
 * @param updatedAt    last modification timestamp.
 */
public record ProductView(
        UUID id,
        String name,
        String description,
        BigDecimal price,
        String location,
        String imageUrl,
        ProductCategory category,
        ProductAvailability availability,
        long version,
        UUID buyerId,
        SellerSummaryView seller,
        Instant createdAt,
        Instant updatedAt
) {

    /**
     * Static Factory Method assembling a {@link ProductView} from domain aggregates.
     *
     * @param product product domain aggregate.
     * @param seller  owning seller domain aggregate.
     * @return immutable {@link ProductView}.
     */
    public static ProductView from(Product product, User seller) {
        return new ProductView(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice().amount(),
                product.getLocation(),
                product.getImageUrl(),
                product.getCategory(),
                product.getAvailability(),
                product.getVersion(),
                product.getBuyerId(),
                SellerSummaryView.from(seller),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
