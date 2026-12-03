package com.rubdev476.nextloot.product.infrastructure.persistence;

import com.rubdev476.nextloot.product.domain.ProductAvailability;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA repository backing {@link ProductPersistenceAdapter}.
 * Supports dynamic PostgreSQL catalog filtering via {@link JpaSpecificationExecutor} and
 * row-level pessimistic locking ({@code SELECT ... FOR UPDATE}) for atomic purchases.
 */
public interface SpringDataProductRepository
        extends JpaRepository<ProductJpaEntity, UUID>, JpaSpecificationExecutor<ProductJpaEntity> {

    /**
     * Finds a non-deleted product by UUID without locking.
     *
     * @param id product UUID.
     * @return matching active product entity.
     */
    Optional<ProductJpaEntity> findByIdAndDeletedAtIsNull(UUID id);

    /**
     * Acquires a PostgreSQL {@code FOR UPDATE} write lock on a single active product row
     * to serialize concurrent purchase transactions and prevent double-selling.
     *
     * @param id product UUID.
     * @return locked active product entity.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ProductJpaEntity p WHERE p.id = :id AND p.deletedAt IS NULL")
    Optional<ProductJpaEntity> findActiveByIdForUpdate(@Param("id") UUID id);

    /**
     * Finds all non-deleted products owned by a seller ordered newest first.
     *
     * @param sellerId seller UUID.
     * @return list of seller's active products (all availabilities).
     */
    List<ProductJpaEntity> findBySellerIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID sellerId);

    /**
     * Finds non-deleted products owned by a seller filtered by availability ordered newest first.
     *
     * @param sellerId     seller UUID.
     * @param availability required availability status (e.g. {@link ProductAvailability#DISPONIBLE}).
     * @return list of matching seller products.
     */
    List<ProductJpaEntity> findBySellerIdAndAvailabilityAndDeletedAtIsNullOrderByCreatedAtDesc(
            UUID sellerId,
            ProductAvailability availability
    );
}
