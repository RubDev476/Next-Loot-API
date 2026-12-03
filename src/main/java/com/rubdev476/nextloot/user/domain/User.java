package com.rubdev476.nextloot.user.domain;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Rich Domain Aggregate Root representing a NextLoot marketplace user (pure Java, zero
 * Spring or JPA dependencies — Hexagonal Architecture + Tactical DDD).
 * Encapsulates onboarding completion, hybrid avatar ownership, account status checks,
 * and {@link UserType} / {@link BusinessProfile} invariants.
 */
public class User {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_PHONE_LENGTH = 20;
    private static final int MAX_AVATAR_URL_LENGTH = 500;

    private final UUID id;
    private final AuthProvider oauthProvider;
    private final String oauthProviderId;
    private final String email;
    private final boolean verified;
    private final boolean enabled;
    private final Set<Role> roles;
    private final Instant createdAt;

    private String name;
    private String phone;
    private String avatarUrl;
    private boolean avatarCustomized;
    private UserType userType;
    private BusinessProfile businessProfile;
    private boolean profileCompleted;
    private Instant updatedAt;

    private User(
            UUID id,
            AuthProvider oauthProvider,
            String oauthProviderId,
            String name,
            String email,
            String phone,
            String avatarUrl,
            boolean avatarCustomized,
            UserType userType,
            BusinessProfile businessProfile,
            boolean verified,
            boolean profileCompleted,
            boolean enabled,
            Set<Role> roles,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.oauthProvider = Objects.requireNonNull(oauthProvider, "oauthProvider must not be null");
        this.oauthProviderId = Objects.requireNonNull(oauthProviderId, "oauthProviderId must not be null");
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.email = Objects.requireNonNull(email, "email must not be null");
        this.phone = phone;
        this.avatarUrl = avatarUrl;
        this.avatarCustomized = avatarCustomized;
        this.userType = Objects.requireNonNull(userType, "userType must not be null");
        this.businessProfile = businessProfile;
        this.verified = verified;
        this.profileCompleted = profileCompleted;
        this.enabled = enabled;
        this.roles = EnumSet.copyOf(Objects.requireNonNull(roles, "roles must not be null"));
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    /**
     * Static Factory Method registering a brand-new user from an OAuth 2.0 login.
     * Starts with {@link Role#ROLE_USER}, {@link UserType#PARTICULAR}, {@code businessProfile = null},
     * {@code profileCompleted = false}, and {@code avatarCustomized = false}.
     *
     * @param profile normalized OAuth profile claims.
     * @return newly created {@link User} aggregate ready for persistence.
     */
    public static User registerFromOAuth(OAuthUserProfile profile) {
        Objects.requireNonNull(profile, "profile must not be null");
        Instant now = Instant.now();
        String trimmedName = profile.name().length() > MAX_NAME_LENGTH
                ? profile.name().substring(0, MAX_NAME_LENGTH)
                : profile.name();

        return new User(
                UUID.randomUUID(),
                profile.provider(),
                profile.providerId(),
                trimmedName,
                profile.email(),
                null,
                profile.avatarUrl(),
                false,
                UserType.PARTICULAR,
                null,
                false,
                false,
                true,
                EnumSet.of(Role.ROLE_USER),
                now,
                now
        );
    }

    /**
     * Static Factory Method reconstituting an existing {@link User} aggregate from persistence.
     *
     * @param id               user UUID.
     * @param oauthProvider    OAuth provider.
     * @param oauthProviderId  provider-scoped subject ID.
     * @param name             display name.
     * @param email            unique email address.
     * @param phone            contact phone number (nullable).
     * @param avatarUrl        profile picture HTTPS URL (nullable).
     * @param avatarCustomized whether the user uploaded a custom avatar.
     * @param userType         account classification ({@code PARTICULAR} or {@code EMPRESA}).
     * @param businessProfile  optional storefront details (non-null only for {@code EMPRESA}).
     * @param verified         verified community badge flag.
     * @param profileCompleted whether post-OAuth onboarding has been completed.
     * @param enabled          account active flag.
     * @param roles            assigned roles set (defaults to {@link Role#ROLE_USER} if empty).
     * @param createdAt        creation timestamp.
     * @param updatedAt        last update timestamp.
     * @return reconstituted {@link User} domain entity.
     */
    public static User reconstitute(
            UUID id,
            AuthProvider oauthProvider,
            String oauthProviderId,
            String name,
            String email,
            String phone,
            String avatarUrl,
            boolean avatarCustomized,
            UserType userType,
            BusinessProfile businessProfile,
            boolean verified,
            boolean profileCompleted,
            boolean enabled,
            Set<Role> roles,
            Instant createdAt,
            Instant updatedAt
    ) {
        Set<Role> safeRoles = (roles == null || roles.isEmpty())
                ? EnumSet.of(Role.ROLE_USER)
                : EnumSet.copyOf(roles);

        return new User(
                id,
                oauthProvider,
                oauthProviderId,
                name,
                email,
                phone,
                avatarUrl,
                avatarCustomized,
                userType,
                businessProfile,
                verified,
                profileCompleted,
                enabled,
                safeRoles,
                createdAt,
                updatedAt
        );
    }

    /**
     * Applies self-service profile updates and post-OAuth onboarding while enforcing
     * {@link UserType} / {@link BusinessProfile} domain invariants. Roles are intentionally
     * immutable from self-service endpoints to eliminate privilege escalation (OWASP API3).
     * <ul>
     *   <li>{@code PARTICULAR}: rejects incoming {@code businessProfile} and clears any previous business data.</li>
     *   <li>{@code EMPRESA}: requires a valid {@link BusinessProfile} (either newly provided or already stored).</li>
     * </ul>
     *
     * @param newName            optional updated display name.
     * @param newPhone           optional updated phone number (blank clears phone, null keeps current).
     * @param newUserType        optional updated account type ({@code PARTICULAR} or {@code EMPRESA}).
     * @param newBusinessProfile optional storefront profile (required when transitioning to {@code EMPRESA}).
     */
    public void updateOwnProfile(
            String newName,
            String newPhone,
            UserType newUserType,
            BusinessProfile newBusinessProfile
    ) {
        assertEnabled();

        if (newName != null) {
            String trimmed = newName.trim();
            if (trimmed.isEmpty() || trimmed.length() > MAX_NAME_LENGTH) {
                throw new BadRequestException("El nombre debe tener entre 1 y 100 caracteres");
            }
            this.name = trimmed;
        }

        if (newPhone != null) {
            String trimmedPhone = newPhone.trim();
            if (trimmedPhone.isEmpty()) {
                this.phone = null;
            } else {
                if (trimmedPhone.length() > MAX_PHONE_LENGTH) {
                    throw new BadRequestException("El teléfono no puede exceder los 20 caracteres");
                }
                this.phone = trimmedPhone;
            }
        }

        UserType targetType = (newUserType != null) ? newUserType : this.userType;
        if (targetType == UserType.PARTICULAR) {
            if (newBusinessProfile != null) {
                throw new BadRequestException(
                        "Los datos comerciales (businessProfile) solo están permitidos para cuentas tipo EMPRESA"
                );
            }
            this.userType = UserType.PARTICULAR;
            this.businessProfile = null;
        } else {
            BusinessProfile resolvedBusinessProfile = (newBusinessProfile != null)
                    ? newBusinessProfile
                    : this.businessProfile;
            if (resolvedBusinessProfile == null) {
                throw new BadRequestException(
                        "Las cuentas tipo EMPRESA deben incluir información comercial (descripción y dirección)"
                );
            }
            this.userType = UserType.EMPRESA;
            this.businessProfile = resolvedBusinessProfile;
        }

        this.profileCompleted = true;
        this.updatedAt = Instant.now();
    }

    /**
     * Replaces the user's avatar with a custom uploaded image URL and locks it so future
     * OAuth 2.0 logins will not overwrite the custom avatar.
     *
     * @param newAvatarUrl validated HTTPS image URL returned by {@code ImageStoragePort}.
     */
    public void updateCustomAvatar(String newAvatarUrl) {
        assertEnabled();
        if (newAvatarUrl == null || newAvatarUrl.isBlank() || newAvatarUrl.length() > MAX_AVATAR_URL_LENGTH) {
            throw new BadRequestException("La URL del avatar no es válida");
        }
        this.avatarUrl = newAvatarUrl.trim();
        this.avatarCustomized = true;
        this.updatedAt = Instant.now();
    }

    /**
     * Synchronizes non-customized metadata during subsequent OAuth logins.
     * Respects the hybrid avatar policy: never overwrites {@link #avatarUrl} once
     * {@link #avatarCustomized} is {@code true}.
     *
     * @param profile fresh profile claims returned by the OAuth provider.
     */
    public void syncFromOAuthLogin(OAuthUserProfile profile) {
        Objects.requireNonNull(profile, "profile must not be null");
        assertEnabled();

        if (!this.avatarCustomized && profile.avatarUrl() != null && !profile.avatarUrl().equals(this.avatarUrl)) {
            this.avatarUrl = profile.avatarUrl();
            this.updatedAt = Instant.now();
        }
    }

    /**
     * Ensures the user account is currently active before performing mutating actions.
     *
     * @throws ForbiddenOperationException if the account has been disabled.
     */
    public void assertEnabled() {
        if (!this.enabled) {
            throw new ForbiddenOperationException("Tu cuenta se encuentra deshabilitada");
        }
    }

    /**
     * Checks whether the user currently holds the specified role.
     *
     * @param role role to check.
     * @return {@code true} if assigned.
     */
    public boolean hasRole(Role role) {
        return role != null && this.roles.contains(role);
    }

    public UUID getId() {
        return id;
    }

    public AuthProvider getOauthProvider() {
        return oauthProvider;
    }

    public String getOauthProviderId() {
        return oauthProviderId;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public boolean isAvatarCustomized() {
        return avatarCustomized;
    }

    public UserType getUserType() {
        return userType;
    }

    public BusinessProfile getBusinessProfile() {
        return businessProfile;
    }

    public boolean isVerified() {
        return verified;
    }

    public boolean isProfileCompleted() {
        return profileCompleted;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Returns an unmodifiable view of the user's roles to protect aggregate encapsulation.
     *
     * @return immutable set of assigned roles.
     */
    public Set<Role> getRoles() {
        return Collections.unmodifiableSet(roles);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
