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
 * and OWASP API3 role self-assignment guards.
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
    private final Instant createdAt;

    private String name;
    private String phone;
    private String avatarUrl;
    private boolean avatarCustomized;
    private UserType userType;
    private boolean profileCompleted;
    private Set<Role> roles;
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
        this.verified = verified;
        this.profileCompleted = profileCompleted;
        this.enabled = enabled;
        this.roles = EnumSet.copyOf(Objects.requireNonNull(roles, "roles must not be null"));
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    /**
     * Static Factory Method registering a brand-new user from an OAuth 2.0 login.
     * Applies the principle of least privilege: starts with {@link Role#ROLE_CLIENTE},
     * {@link UserType#PARTICULAR}, {@code profileCompleted = false}, and {@code avatarCustomized = false}.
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
                false,
                false,
                true,
                EnumSet.of(Role.ROLE_CLIENTE),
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
     * @param verified         verified community badge flag.
     * @param profileCompleted whether post-OAuth onboarding has been completed.
     * @param enabled          account active flag.
     * @param roles            assigned roles set (must be non-empty).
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
            boolean verified,
            boolean profileCompleted,
            boolean enabled,
            Set<Role> roles,
            Instant createdAt,
            Instant updatedAt
    ) {
        Set<Role> safeRoles = (roles == null || roles.isEmpty())
                ? EnumSet.of(Role.ROLE_CLIENTE)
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
                verified,
                profileCompleted,
                enabled,
                safeRoles,
                createdAt,
                updatedAt
        );
    }

    /**
     * Applies partial or full self-service profile updates (including post-OAuth onboarding)
     * while enforcing domain invariants and OWASP API3 privilege-escalation protection.
     *
     * @param newName        updated display name (optional; kept unchanged if null).
     * @param newPhone       updated phone number (optional; blank clears phone, null keeps current).
     * @param newUserType    updated account type (optional; kept unchanged if null).
     * @param requestedRoles updated self-assignable roles (optional; kept unchanged if null).
     * @throws ForbiddenOperationException if the account is disabled or requests a privileged role like {@link Role#ROLE_ADMIN}.
     * @throws BadRequestException         if name/phone/roles violate domain constraints.
     */
    public void updateOwnProfile(
            String newName,
            String newPhone,
            UserType newUserType,
            Set<Role> requestedRoles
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

        if (newUserType != null) {
            this.userType = newUserType;
        }

        if (requestedRoles != null) {
            applySelfAssignableRoles(requestedRoles);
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

    /**
     * Convenience guard indicating whether the user is allowed to sell products.
     *
     * @return {@code true} if the user holds {@link Role#ROLE_PROVEEDOR}.
     */
    public boolean isProvider() {
        return hasRole(Role.ROLE_PROVEEDOR);
    }

    /**
     * Validates and applies requested self-service roles while blocking privilege escalation
     * (OWASP API3) and preserving any pre-existing {@link Role#ROLE_ADMIN} assignment.
     *
     * @param requestedRoles roles submitted by the authenticated user.
     */
    private void applySelfAssignableRoles(Set<Role> requestedRoles) {
        if (requestedRoles.isEmpty()) {
            throw new BadRequestException("Debes seleccionar al menos un rol (CLIENTE o PROVEEDOR)");
        }

        for (Role role : requestedRoles) {
            if (role == null) {
                throw new BadRequestException("Se envió un rol inválido");
            }
            if (!role.isSelfAssignable()) {
                throw new ForbiddenOperationException("No tienes permiso para asignarte el rol solicitado");
            }
        }

        EnumSet<Role> updated = EnumSet.copyOf(requestedRoles);
        // Preserve ROLE_ADMIN if already assigned so an operator editing their profile keeps access.
        if (this.roles.contains(Role.ROLE_ADMIN)) {
            updated.add(Role.ROLE_ADMIN);
        }
        this.roles = updated;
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
