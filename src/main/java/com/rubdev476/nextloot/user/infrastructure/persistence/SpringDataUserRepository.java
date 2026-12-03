package com.rubdev476.nextloot.user.infrastructure.persistence;

import com.rubdev476.nextloot.user.domain.AuthProvider;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA repository backing {@link UserPersistenceAdapter}.
 * Uses {@link EntityGraph} on aggregate lookups so the lazy {@code roles} collection is
 * fetched in a single JOIN without triggering N+1 queries or {@code LazyInitializationException}
 * under {@code open-in-view: false}.
 */
public interface SpringDataUserRepository extends JpaRepository<UserJpaEntity, UUID> {

    /**
     * Loads a user and their roles in a single query by UUID.
     *
     * @param id user UUID.
     * @return matching entity with initialized roles.
     */
    @EntityGraph(attributePaths = "roles")
    Optional<UserJpaEntity> findWithRolesById(UUID id);

    /**
     * Batch-loads multiple users along with their roles in a single query to avoid N+1 lookups.
     *
     * @param ids collection of user UUIDs.
     * @return list of matching user entities with initialized roles.
     */
    @EntityGraph(attributePaths = "roles")
    List<UserJpaEntity> findWithRolesByIdIn(Collection<UUID> ids);

    /**
     * Loads a user and their roles by OAuth provider and subject ID.
     *
     * @param oauthProvider   external OAuth provider.
     * @param oauthProviderId provider-scoped subject ID.
     * @return matching entity with initialized roles.
     */
    @EntityGraph(attributePaths = "roles")
    Optional<UserJpaEntity> findWithRolesByOauthProviderAndOauthProviderId(
            AuthProvider oauthProvider,
            String oauthProviderId
    );

    /**
     * Loads a user and their roles by normalized email address.
     *
     * @param email lowercase email address.
     * @return matching entity with initialized roles.
     */
    @EntityGraph(attributePaths = "roles")
    Optional<UserJpaEntity> findWithRolesByEmail(String email);

    /**
     * Counts active, non-deleted, available marketplace products published by the given seller.
     * Uses the partial PostgreSQL index {@code idx_products_seller_active}.
     *
     * @param sellerId seller UUID.
     * @return active listings count.
     */
    @Query(
            value = """
                    SELECT COUNT(*)
                    FROM products
                    WHERE seller_id = :sellerId
                      AND deleted_at IS NULL
                      AND availability = 'DISPONIBLE'
                    """,
            nativeQuery = true
    )
    long countActiveProductsBySellerId(@Param("sellerId") UUID sellerId);
}
