package com.rubdev476.nextloot.auth.infrastructure.persistence;

import com.rubdev476.nextloot.auth.domain.RefreshToken;
import com.rubdev476.nextloot.auth.domain.RefreshTokenRepositoryPort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence Adapter (Hexagonal Architecture — Adapter pattern) implementing
 * {@link RefreshTokenRepositoryPort}.
 * Notably executes {@link #revokeFamily(UUID, Instant)} under {@link Propagation#REQUIRES_NEW}
 * so stolen-token Reuse Detection revocations always commit permanently to PostgreSQL even
 * when {@code RefreshSessionUseCase} subsequently throws {@code UnauthorizedException} (401).
 */
@Repository
public class RefreshTokenPersistenceAdapter implements RefreshTokenRepositoryPort {

    private final SpringDataRefreshTokenRepository jpaRepository;

    /**
     * Creates the adapter with constructor-injected Spring Data repository.
     *
     * @param jpaRepository Spring Data refresh token repository.
     */
    public RefreshTokenPersistenceAdapter(SpringDataRefreshTokenRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public RefreshToken save(RefreshToken token) {
        RefreshTokenJpaEntity entity = jpaRepository.findById(token.getId())
                .orElseGet(RefreshTokenJpaEntity::new);
        entity.setId(token.getId());
        entity.setUserId(token.getUserId());
        entity.setTokenHash(token.getTokenHash());
        entity.setFamilyId(token.getFamilyId());
        entity.setExpiresAt(token.getExpiresAt());
        entity.setRevokedAt(token.getRevokedAt());
        entity.setReplacedByHash(token.getReplacedByHash());
        entity.setIpAddress(token.getIpAddress());
        entity.setUserAgent(token.getUserAgent());
        entity.setCreatedAt(token.getCreatedAt());

        RefreshTokenJpaEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<RefreshToken> findByTokenHash(String tokenHash) {
        return jpaRepository.findByTokenHash(tokenHash).map(this::toDomain);
    }

    /**
     * Commits family-wide token revocation in an isolated transaction so throwing 401
     * during reuse detection never rolls back the security containment action.
     *
     * @param familyId  session family UUID.
     * @param revokedAt revocation timestamp.
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamily(UUID familyId, Instant revokedAt) {
        jpaRepository.revokeFamily(familyId, revokedAt);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAllByUserId(UUID userId, Instant revokedAt) {
        jpaRepository.revokeAllByUserId(userId, revokedAt);
    }

    private RefreshToken toDomain(RefreshTokenJpaEntity entity) {
        return RefreshToken.reconstitute(
                entity.getId(),
                entity.getUserId(),
                entity.getTokenHash(),
                entity.getFamilyId(),
                entity.getExpiresAt(),
                entity.getRevokedAt(),
                entity.getReplacedByHash(),
                entity.getIpAddress(),
                entity.getUserAgent(),
                entity.getCreatedAt()
        );
    }
}
