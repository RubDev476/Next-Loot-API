package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Strategy Registry resolving the appropriate {@link OAuthUserInfoExtractor} for a given
 * OAuth 2.0 client registration ID (Google today, extensible to Facebook without modification).
 */
@Component
public class OAuthUserInfoExtractorRegistry {

    private final List<OAuthUserInfoExtractor> extractors;

    /**
     * Creates the registry with all available {@link OAuthUserInfoExtractor} strategies injected by Spring.
     *
     * @param extractors registered provider claim extractors.
     */
    public OAuthUserInfoExtractorRegistry(List<OAuthUserInfoExtractor> extractors) {
        this.extractors = extractors;
    }

    /**
     * Resolves the matching provider strategy and extracts a normalized {@link OAuthUserProfile}.
     *
     * @param registrationId OAuth 2.0 provider registration ID (e.g. {@code "google"}).
     * @param oauth2User     authenticated OAuth 2.0 principal.
     * @return normalized domain profile.
     * @throws OAuth2AuthenticationException if no strategy supports the given provider.
     */
    public OAuthUserProfile extract(String registrationId, OAuth2User oauth2User) {
        return extractors.stream()
                .filter(extractor -> extractor.supports(registrationId))
                .findFirst()
                .orElseThrow(() -> new OAuth2AuthenticationException(
                        new OAuth2Error("unsupported_provider", "Unsupported OAuth2 provider: " + registrationId, null)
                ))
                .extract(oauth2User);
    }
}
