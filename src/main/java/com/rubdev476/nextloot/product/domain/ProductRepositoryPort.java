package com.rubdev476.nextloot.product.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound Repository Port (Hexagonal Architecture) defining persistence and concurrency-safe
 * lookup operations for the {@link Product} aggregate without exposing Spring Data or JPA types.
 */
public interface ProductRepositoryPort {

    /**
     * Finds a non-deleted product by its public UUID.
     *
     * @param id product UUID.
     * @return matching active {@link Product}, if present.
     */
    Optional<Product> findActiveById(UUID id);

    /**
     * Finds a non-deleted product acquiring a pessimistic row-level write lock
     * ({@code SELECT ... FOR UPDATE}) to guarantee atomic P2P purchases under high concurrency.
     *
     * @param id product UUID.
     * @return locked active {@link Product}, if present.
     */
    Optional<Product> findActiveByIdForUpdate(UUID id);

    /**
     * Executes a dynamic, paginated PostgreSQL catalog search over non-deleted products.
     *
     * @param criteria validated search filters, sort order, and page bounds.
     * @return pure domain {@link ProductPageResult}.
     */
    ProductPageResult searchActive(ProductSearchCriteria criteria);

    /**
     * Lists non-deleted products belonging to a specific seller.
     *
     * @param sellerId           seller UUID.
     * @param includeUnavailable {@code true} for {@code /users/me/products} (includes {@code AGOTADO}/{@code PROXIMAMENTE});
     *                           {@code false} for public seller profiles (only {@code DISPONIBLE}).
     * @return ordered list of seller products (newest first).
     */
    List<Product> findActiveBySellerId(UUID sellerId, boolean includeUnavailable);

    /**
     * Persists a new or modified {@link Product} aggregate (participating in optimistic locking).
     *
     * @param product domain aggregate to save.
     * @return saved domain aggregate reflecting the latest version and timestamps.
     */
    Product save(Product product);
}
