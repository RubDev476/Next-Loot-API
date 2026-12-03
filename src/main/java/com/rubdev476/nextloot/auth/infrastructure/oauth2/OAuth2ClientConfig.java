package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/**
 * Strategy + Fallback Configuration for external OAuth 2.0 providers (Google today, extensible to Facebook).
 * <ul>
 *   <li><strong>Active Strategy:</strong> When both {@code GOOGLE_CLIENT_ID} and {@code GOOGLE_CLIENT_SECRET}
 *       are non-blank, registers a {@link ClientRegistrationRepository} enabling
 *       {@code GET /oauth2/authorization/google}.</li>
 *   <li><strong>Fallback Strategy:</strong> When credentials are omitted in {@code dev}, skips OAuth2 client
 *       registration cleanly so the API starts with zero configuration using {@code /api/v1/auth/dev-login}.</li>
 * </ul>
 */
@Configuration
public class OAuth2ClientConfig {

    private static final Logger log = LoggerFactory.getLogger(OAuth2ClientConfig.class);
    private static final String GOOGLE_AUTHORIZATION_URL = "/oauth2/authorization/google";

    /**
     * Registers Google's OAuth 2.0 / OIDC client when valid credentials are configured in the environment.
     *
     * @param googleClientId     Google OAuth 2.0 Client ID.
     * @param googleClientSecret Google OAuth 2.0 Client Secret.
     * @return {@link ClientRegistrationRepository} containing the Google registration.
     */
    @Bean
    @ConditionalOnExpression(
            "!'${nextloot.security.oauth2.google.client-id:}'.trim().isEmpty() "
                    + "&& !'${nextloot.security.oauth2.google.client-secret:}'.trim().isEmpty()"
    )
    public ClientRegistrationRepository googleClientRegistrationRepository(
            @Value("${nextloot.security.oauth2.google.client-id}") String googleClientId,
            @Value("${nextloot.security.oauth2.google.client-secret}") String googleClientSecret
    ) {
        ClientRegistration google = CommonOAuth2Provider.GOOGLE.getBuilder(GoogleOAuthUserInfoExtractor.REGISTRATION_ID)
                .clientId(googleClientId.trim())
                .clientSecret(googleClientSecret.trim())
                .scope("openid", "profile", "email")
                .build();

        log.info("Google OAuth 2.0 login ACTIVE ({})", GOOGLE_AUTHORIZATION_URL);
        return new InMemoryClientRegistrationRepository(google);
    }

    /**
     * Active status descriptor bean exposed to {@code GET /api/v1/auth/providers} when Google OAuth 2.0 is active.
     *
     * @param repository registered OAuth 2.0 client repository.
     * @return status descriptor advertising active Google login.
     */
    @Bean
    @ConditionalOnExpression(
            "!'${nextloot.security.oauth2.google.client-id:}'.trim().isEmpty() "
                    + "&& !'${nextloot.security.oauth2.google.client-secret:}'.trim().isEmpty()"
    )
    public OAuth2ProvidersStatus activeOAuth2ProvidersStatus(ClientRegistrationRepository repository) {
        boolean googleConfigured = repository.findByRegistrationId(GoogleOAuthUserInfoExtractor.REGISTRATION_ID) != null;
        return new OAuth2ProvidersStatus(googleConfigured, googleConfigured ? GOOGLE_AUTHORIZATION_URL : null);
    }

    /**
     * Fallback status descriptor bean activated when Google OAuth 2.0 credentials are not set in {@code dev}.
     *
     * @return status descriptor advertising Google login disabled.
     */
    @Bean
    @ConditionalOnMissingBean(OAuth2ProvidersStatus.class)
    public OAuth2ProvidersStatus fallbackOAuth2ProvidersStatus() {
        log.info("Google OAuth 2.0 disabled (missing GOOGLE_CLIENT_ID/GOOGLE_CLIENT_SECRET); "
                + "using /api/v1/auth/dev-login fallback in dev");
        return new OAuth2ProvidersStatus(false, null);
    }

    /**
     * Immutable Value Object reporting which OAuth 2.0 providers are active at runtime.
     *
     * @param googleEnabled          whether Google OAuth 2.0 login is enabled.
     * @param googleAuthorizationUrl relative endpoint to start Google login (or {@code null} when disabled).
     */
    public record OAuth2ProvidersStatus(
            boolean googleEnabled,
            String googleAuthorizationUrl
    ) {
    }
}
