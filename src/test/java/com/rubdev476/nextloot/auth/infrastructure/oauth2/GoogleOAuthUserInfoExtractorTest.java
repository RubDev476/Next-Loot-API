package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GoogleOAuthUserInfoExtractorTest {

    private final GoogleOAuthUserInfoExtractor extractor = new GoogleOAuthUserInfoExtractor();
    private final OAuthUserInfoExtractorRegistry registry = new OAuthUserInfoExtractorRegistry(List.of(extractor));

    private OAuth2User oauthUser(Map<String, Object> attrs) {
        return new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                attrs,
                "sub"
        );
    }

    @Test
    void extract_returnsNormalizedGoogleProfile_whenEmailVerified() {
        OAuth2User googleUser = oauthUser(Map.of(
                "sub", "google-10987654321",
                "email", "gamer@gmail.com",
                "email_verified", true,
                "name", "Ruben Gamer",
                "picture", "https://lh3.googleusercontent.com/avatar.jpg"
        ));

        OAuthUserProfile profile = registry.extract("google", googleUser);

        assertThat(profile.provider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(profile.providerId()).isEqualTo("google-10987654321");
        assertThat(profile.email()).isEqualTo("gamer@gmail.com");
        assertThat(profile.name()).isEqualTo("Ruben Gamer");
        assertThat(profile.avatarUrl()).isEqualTo("https://lh3.googleusercontent.com/avatar.jpg");
    }

    @Test
    void extract_throwsOAuth2Exception_whenEmailNotVerified() {
        OAuth2User unverified = oauthUser(Map.of(
                "sub", "google-123",
                "email", "unverified@gmail.com",
                "email_verified", false,
                "name", "Unverified User"
        ));

        assertThatThrownBy(() -> extractor.extract(unverified))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("email_not_verified"));
    }

    @Test
    void extract_throwsOAuth2Exception_whenRequiredEmailClaimMissing() {
        OAuth2User missingEmail = oauthUser(Map.of(
                "sub", "google-123",
                "email_verified", true
        ));

        assertThatThrownBy(() -> extractor.extract(missingEmail))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("invalid_user_info"));
    }

    @Test
    void registry_throwsUnsupportedProvider_whenUnknownRegistrationId() {
        OAuth2User user = oauthUser(Map.of("sub", "123"));

        assertThatThrownBy(() -> registry.extract("github", user))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("unsupported_provider"));
    }
}
