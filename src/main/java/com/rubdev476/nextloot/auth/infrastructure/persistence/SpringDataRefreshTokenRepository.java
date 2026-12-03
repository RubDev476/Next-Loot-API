package com.rubdev476.nextloot.auth.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA repository backing {@link RefreshTokenPersistenceAdapter}.
 */
public interface SpringDataRefreshTokenRepository extends JpaRepository<RefreshTokenJpaEntity, UUID> {

    /**
     * Looks up a persisted refresh token by its SHA-256 hash.
     *
     * @param tokenHash 64-character SHA-256 hex digest.
     * @return matching token entity.
     */
    Optional<RefreshTokenJpaEntity> findByTokenHash(String tokenHash);

    /**
     * Revokes all unrevoked refresh tokens within a compromised or logged-out family.
     *
     * @param familyId  session family UUID.
     * @param revokedAt revocation timestamp.
     * @return number of rows revoked.
     */
    @Modifying
    @Query("UPDATE RefreshTokenJpaEntity t SET t.revokedAt = :revokedAt WHERE t.familyId = :familyId AND t.revokedAt IS NULL")
    int revokeFamily(@Param("familyId") UUID familyId, @Param("revokedAt") Instant revokedAt);

    /**
     * Revokes all unrevoked refresh tokens belonging to a user across all devices.
     *
     * @param userId    user UUID.
     * @param revokedAt revocation timestamp.
     * @return number of rows revoked.
     */
    @Modifying
    @Query("UPDATE RefreshTokenJpaEntity t SET t.revokedAt = :revokedAt WHERE t.userId = :userId AND t.revokedAt IS NULL")
    int revokeAllByUserId(@Param("userId") UUID userId, @Param("revokedAt") Instant revokedAt);
}
