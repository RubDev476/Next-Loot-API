package com.rubdev476.nextloot.user.domain;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Outbound Repository Port (Hexagonal Architecture) defining persistence operations
 * for the {@link User} aggregate without exposing Spring Data or JPA types to the domain.
 */
public interface UserRepositoryPort {

    /**
     * Finds a user by their public UUID.
     *
     * @param id user UUID.
     * @return matching {@link User} aggregate, if present.
     */
    Optional<User> findById(UUID id);

    /**
     * Batch-loads multiple users by their UUIDs in a single query to avoid N+1 lookups
     * when assembling paginated marketplace catalog responses.
     *
     * @param ids set of user UUIDs to fetch.
     * @return map keyed by user UUID containing all found aggregates.
     */
    Map<UUID, User> findAllByIds(Set<UUID> ids);

    /**
     * Finds a user by their external OAuth provider and provider-scoped subject identifier.
     *
     * @param provider   external OAuth provider (e.g. {@link AuthProvider#GOOGLE}).
     * @param providerId subject ID issued by the provider.
     * @return matching {@link User} aggregate, if present.
     */
    Optional<User> findByOAuthProviderAndProviderId(AuthProvider provider, String providerId);

    /**
     * Finds a user by normalized email address.
     *
     * @param email lowercase email address.
     * @return matching {@link User} aggregate, if present.
     */
    Optional<User> findByEmail(String email);

    /**
     * Persists a new or modified {@link User} aggregate and returns the saved state.
     *
     * @param user domain aggregate to persist.
     * @return persisted {@link User} aggregate.
     */
    User save(User user);

    /**
     * Counts currently active (non-deleted and available) marketplace listings owned by a seller.
     *
     * @param sellerId seller UUID.
     * @return number of active listings.
     */
    long countActiveProductsBySellerId(UUID sellerId);
}
