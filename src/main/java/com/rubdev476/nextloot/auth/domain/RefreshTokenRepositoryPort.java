package com.rubdev476.nextloot.auth.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound Repository Port (Hexagonal Architecture) for persisting and revoking
 * SHA-256 hashed {@link RefreshToken} records without exposing JPA types to the domain.
 */
public interface RefreshTokenRepositoryPort {

    /**
     * Persists a newly issued or rotated refresh token.
     *
     * @param token refresh token entity.
     * @return saved {@link RefreshToken}.
     */
    RefreshToken save(RefreshToken token);

    /**
     * Finds a refresh token record by its 64-character SHA-256 hash.
     *
     * @param tokenHash lowercase SHA-256 hex digest.
     * @return matching {@link RefreshToken}, if present.
     */
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Revokes every unrevoked token belonging to {@code familyId} in an independent transaction
     * ({@code REQUIRES_NEW}) so theft/reuse revocations commit even when the caller throws 401.
     *
     * @param familyId  session family UUID.
     * @param revokedAt revocation timestamp.
     */
    void revokeFamily(UUID familyId, Instant revokedAt);

    /**
     * Revokes all active refresh tokens owned by a specific user (global logout).
     *
     * @param userId    owner user UUID.
     * @param revokedAt revocation timestamp.
     */
    void revokeAllByUserId(UUID userId, Instant revokedAt);
}
