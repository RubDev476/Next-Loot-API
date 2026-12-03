package com.rubdev476.nextloot.product.domain;

import com.rubdev476.nextloot.shared.domain.BadRequestException;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Immutable Value Object (Java {@code record}) encapsulating public marketplace catalog
 * filters, sorting, and bounded pagination parameters.
 * The public catalog always displays only {@link ProductAvailability#DISPONIBLE} listings
 * (unavailable items remain accessible via direct product detail or owner inventory endpoints).
 * Enforces OWASP API4 resource-consumption caps ({@code size} bounded to {@value #MAX_PAGE_SIZE})
 * and valid price bounds ({@code minPrice <= maxPrice}).
 *
 * @param query    optional free-text keyword matched against name, description, and location.
 * @param category optional hardware category filter.
 * @param minPrice optional inclusive minimum price filter.
 * @param maxPrice optional inclusive maximum price filter.
 * @param sellerId optional seller UUID filter.
 * @param sort     optional whitelisted sort option ({@code newest}, {@code oldest}, {@code price_asc}, {@code price_desc}).
 * @param page     zero-based page number ({@code >= 0}).
 * @param size     page size ({@code 1..50}, defaults to {@value #DEFAULT_PAGE_SIZE}).
 */
public record ProductSearchCriteria(
        String query,
        ProductCategory category,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        UUID sellerId,
        String sort,
        int page,
        int size
) {

    /** Default number of listings returned per catalog page. */
    public static final int DEFAULT_PAGE_SIZE = 12;

    /** Strict upper pagination cap protecting PostgreSQL and memory (OWASP API4). */
    public static final int MAX_PAGE_SIZE = 50;

    /**
     * Compact constructor normalizing text/sort inputs and validating numeric invariants.
     */
    public ProductSearchCriteria {
        query = (query == null || query.isBlank()) ? null : query.trim();
        sort = (sort == null || sort.isBlank()) ? "newest" : sort.trim().toLowerCase();

        if (minPrice != null && minPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("El precio mínimo no puede ser negativo");
        }
        if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("El precio máximo no puede ser negativo");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BadRequestException("El precio mínimo no puede ser mayor al precio máximo");
        }
        if (page < 0) {
            throw new BadRequestException("El número de página no puede ser negativo");
        }
        if (size <= 0) {
            size = DEFAULT_PAGE_SIZE;
        }
        if (size > MAX_PAGE_SIZE) {
            throw new BadRequestException("El tamaño máximo de página permitido es " + MAX_PAGE_SIZE);
        }
    }
}
