package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import org.springframework.security.oauth2.core.user.OAuth2User;

/**
 * Strategy interface (Strategy pattern — Open/Closed Principle) normalizing provider-specific
 * OAuth 2.0 / OIDC user attributes into a pure domain {@link OAuthUserProfile}.
 * Adding future providers (such as Facebook) only requires adding a new implementation
 * without modifying the OAuth success handler or user provisioning use case.
 */
public interface OAuthUserInfoExtractor {

    /**
     * Checks whether this strategy handles the given Spring Security OAuth2 client registration ID.
     *
     * @param registrationId lowercase provider registration ID (for example {@code "google"}).
     * @return {@code true} if this strategy supports the provider.
     */
    boolean supports(String registrationId);

    /**
     * Extracts and validates normalized identity claims from the authenticated {@link OAuth2User}.
     *
     * @param oauth2User principal returned by Spring Security's OAuth2 / OIDC user service.
     * @return normalized domain {@link OAuthUserProfile}.
     */
    OAuthUserProfile extract(OAuth2User oauth2User);
}
