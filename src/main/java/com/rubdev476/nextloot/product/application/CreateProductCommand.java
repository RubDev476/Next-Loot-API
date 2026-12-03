package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductCategory;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;

import java.math.BigDecimal;

/**
 * Immutable Command DTO (Java {@code record}, Command pattern) carrying validated product
 * publication input into {@link CreateProductUseCase}.
 *
 * @param name         listing title.
 * @param description  hardware specifications and condition.
 * @param price        positive numeric price in USD.
 * @param location     seller location.
 * @param category     hardware category.
 * @param availability optional initial availability (defaults to {@code DISPONIBLE}).
 * @param image        binary image upload request validated via Magic Bytes.
 */
public record CreateProductCommand(
        String name,
        String description,
        BigDecimal price,
        String location,
        ProductCategory category,
        ProductAvailability availability,
        ImageUploadRequest image
) {
}
