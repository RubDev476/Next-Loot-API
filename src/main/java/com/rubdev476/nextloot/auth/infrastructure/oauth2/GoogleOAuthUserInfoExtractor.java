package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Concrete Strategy implementation of {@link OAuthUserInfoExtractor} for Google OIDC / OAuth 2.0.
 * Strictly validates that Google reports {@code email_verified = true} before allowing account
 * provisioning or login (OWASP API2 anti-account-takeover protection).
 */
@Component
public class GoogleOAuthUserInfoExtractor implements OAuthUserInfoExtractor {

    /** Spring Security client registration ID for Google. */
    public static final String REGISTRATION_ID = "google";

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean supports(String registrationId) {
        return REGISTRATION_ID.equalsIgnoreCase(registrationId);
    }

    /**
     * Extracts Google's OIDC claims ({@code sub}, {@code email}, {@code email_verified},
     * {@code name}, {@code picture}) into a normalized {@link OAuthUserProfile}.
     *
     * @param oauth2User authenticated Google OIDC principal.
     * @return normalized domain profile.
     * @throws OAuth2AuthenticationException when required claims are missing or email is unverified.
     */
    @Override
    public OAuthUserProfile extract(OAuth2User oauth2User) {
        Map<String, Object> attributes = oauth2User.getAttributes();

        String subject = asNonBlankString(attributes.get("sub"));
        String email = asNonBlankString(attributes.get("email"));
        Boolean emailVerified = parseBoolean(attributes.get("email_verified"));
        String name = asNonBlankString(attributes.get("name"));
        String picture = asNonBlankString(attributes.get("picture"));

        if (subject == null || email == null) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("invalid_user_info", "Missing required Google identity claims", null)
            );
        }

        if (!Boolean.TRUE.equals(emailVerified)) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("email_not_verified", "Google account email is not verified", null)
            );
        }

        String displayName = name != null ? name : email.substring(0, email.indexOf('@'));
        return new OAuthUserProfile(AuthProvider.GOOGLE, subject, email, displayName, picture);
    }

    private static String asNonBlankString(Object value) {
        if (value instanceof String str && !str.isBlank()) {
            return str.trim();
        }
        return null;
    }

    private static Boolean parseBoolean(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String str) {
            return Boolean.parseBoolean(str.trim());
        }
        return Boolean.FALSE;
    }
}
