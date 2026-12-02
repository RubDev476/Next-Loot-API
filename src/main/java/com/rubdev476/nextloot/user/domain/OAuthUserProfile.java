package com.rubdev476.nextloot.user.domain;

import com.rubdev476.nextloot.shared.domain.BadRequestException;

/**
 * Provider-agnostic Value Object (Java {@code record}) carrying normalized identity claims
 * extracted from an OAuth 2.0 provider (Google today, Facebook in the future).
 * Keeps user provisioning completely decoupled from Spring Security OAuth2 classes.
 *
 * @param provider   external OAuth provider identifier.
 * @param providerId stable unique subject/account ID issued by the provider.
 * @param email      normalized lowercase email address from the provider.
 * @param name       display name provided by the OAuth account.
 * @param avatarUrl  initial profile picture URL supplied by the provider (optional).
 */
public record OAuthUserProfile(
        AuthProvider provider,
        String providerId,
        String email,
        String name,
        String avatarUrl
) {

    /**
     * Compact constructor enforcing non-empty core identity fields and normalizing email/name.
     */
    public OAuthUserProfile {
        if (provider == null) {
            throw new BadRequestException("El proveedor de autenticación es obligatorio");
        }
        if (providerId == null || providerId.isBlank()) {
            throw new BadRequestException("El identificador del proveedor OAuth es obligatorio");
        }
        if (email == null || email.isBlank()) {
            throw new BadRequestException("El correo electrónico del proveedor OAuth es obligatorio");
        }
        if (name == null || name.isBlank()) {
            throw new BadRequestException("El nombre del usuario es obligatorio");
        }
        providerId = providerId.trim();
        email = email.trim().toLowerCase();
        name = name.trim();
        avatarUrl = (avatarUrl == null || avatarUrl.isBlank()) ? null : avatarUrl.trim();
    }
}
