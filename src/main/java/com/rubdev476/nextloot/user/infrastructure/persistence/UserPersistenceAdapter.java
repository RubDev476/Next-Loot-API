package com.rubdev476.nextloot.user.infrastructure.persistence;

import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.BusinessProfile;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import com.rubdev476.nextloot.user.domain.UserType;
import org.springframework.stereotype.Repository;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Persistence Adapter (Hexagonal Architecture — Adapter pattern) implementing
 * {@link UserRepositoryPort} via {@link SpringDataUserRepository}.
 * Translates bidirectionally between JPA entities and pure Java {@link User} domain aggregates.
 */
@Repository
public class UserPersistenceAdapter implements UserRepositoryPort {

    private final SpringDataUserRepository jpaRepository;

    /**
     * Creates the adapter with constructor-injected Spring Data repository.
     *
     * @param jpaRepository Spring Data JPA user repository.
     */
    public UserPersistenceAdapter(SpringDataUserRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<User> findById(UUID id) {
        return jpaRepository.findWithRolesById(id).map(this::toDomain);
    }

    @Override
    public Map<UUID, User> findAllByIds(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return jpaRepository.findWithRolesByIdIn(ids).stream()
                .map(this::toDomain)
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    @Override
    public Optional<User> findByOAuthProviderAndProviderId(AuthProvider provider, String providerId) {
        return jpaRepository.findWithRolesByOauthProviderAndOauthProviderId(provider, providerId)
                .map(this::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return jpaRepository.findWithRolesByEmail(email).map(this::toDomain);
    }

    /**
     * Persists a new or modified domain {@link User}. Reuses the managed JPA entity when updating
     * so Hibernate cleanly synchronizes the {@code user_roles} element collection.
     *
     * @param user domain aggregate to save.
     * @return saved domain aggregate.
     */
    @Override
    public User save(User user) {
        UserJpaEntity entity = jpaRepository.findWithRolesById(user.getId())
                .orElseGet(UserJpaEntity::new);

        applyToEntity(user, entity);
        UserJpaEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public long countActiveProductsBySellerId(UUID sellerId) {
        return jpaRepository.countActiveProductsBySellerId(sellerId);
    }

    /**
     * Maps a JPA entity to a pure domain {@link User} aggregate via its reconstitution factory.
     *
     * @param entity JPA entity with initialized roles.
     * @return pure domain {@link User}.
     */
    private User toDomain(UserJpaEntity entity) {
        BusinessProfile businessProfile = null;
        if (entity.getUserType() == UserType.EMPRESA
                && entity.getBusinessDescription() != null
                && entity.getBusinessAddress() != null) {
            businessProfile = new BusinessProfile(
                    entity.getBusinessDescription(),
                    entity.getBusinessAddress(),
                    entity.getBusinessHours(),
                    entity.getWebsiteUrl()
            );
        }

        return User.reconstitute(
                entity.getId(),
                entity.getOauthProvider(),
                entity.getOauthProviderId(),
                entity.getName(),
                entity.getEmail(),
                entity.getPhone(),
                entity.getAvatarUrl(),
                entity.isAvatarCustomized(),
                entity.getUserType(),
                businessProfile,
                entity.isVerified(),
                entity.isProfileCompleted(),
                entity.isEnabled(),
                entity.getRoles(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    /**
     * Copies domain state into a JPA entity prior to persistence.
     *
     * @param user   domain aggregate source.
     * @param entity target JPA entity.
     */
    private void applyToEntity(User user, UserJpaEntity entity) {
        entity.setId(user.getId());
        entity.setOauthProvider(user.getOauthProvider());
        entity.setOauthProviderId(user.getOauthProviderId());
        entity.setName(user.getName());
        entity.setEmail(user.getEmail());
        entity.setPhone(user.getPhone());
        entity.setAvatarUrl(user.getAvatarUrl());
        entity.setAvatarCustomized(user.isAvatarCustomized());
        entity.setUserType(user.getUserType());

        BusinessProfile bp = user.getBusinessProfile();
        if (bp != null) {
            entity.setBusinessDescription(bp.description());
            entity.setBusinessAddress(bp.address());
            entity.setBusinessHours(bp.businessHours());
            entity.setWebsiteUrl(bp.websiteUrl());
        } else {
            entity.setBusinessDescription(null);
            entity.setBusinessAddress(null);
            entity.setBusinessHours(null);
            entity.setWebsiteUrl(null);
        }

        entity.setVerified(user.isVerified());
        entity.setProfileCompleted(user.isProfileCompleted());
        entity.setEnabled(user.isEnabled());
        entity.setCreatedAt(user.getCreatedAt());
        entity.setUpdatedAt(user.getUpdatedAt());

        if (entity.getRoles() == null) {
            entity.setRoles(new HashSet<>());
        }
        entity.getRoles().clear();
        entity.getRoles().addAll(user.getRoles());
    }
}
