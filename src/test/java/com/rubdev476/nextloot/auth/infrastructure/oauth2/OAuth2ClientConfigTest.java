package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

import static org.assertj.core.api.Assertions.assertThat;

class OAuth2ClientConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(OAuth2ClientConfig.class);

    @Test
    void activatesFallbackStatusAndSkipsClientRepo_whenGoogleCredentialsMissing() {
        contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(ClientRegistrationRepository.class);
            assertThat(context).hasSingleBean(OAuth2ClientConfig.OAuth2ProvidersStatus.class);
            OAuth2ClientConfig.OAuth2ProvidersStatus status =
                    context.getBean(OAuth2ClientConfig.OAuth2ProvidersStatus.class);
            assertThat(status.googleEnabled()).isFalse();
            assertThat(status.googleAuthorizationUrl()).isNull();
        });
    }

    @Test
    void activatesGoogleClientRegistration_whenCredentialsProvided() {
        contextRunner
                .withPropertyValues(
                        "nextloot.security.oauth2.google.client-id=test-google-client-id",
                        "nextloot.security.oauth2.google.client-secret=test-google-client-secret"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ClientRegistrationRepository.class);
                    ClientRegistration google = context.getBean(ClientRegistrationRepository.class)
                            .findByRegistrationId("google");
                    assertThat(google).isNotNull();
                    assertThat(google.getClientId()).isEqualTo("test-google-client-id");
                    assertThat(google.getScopes()).contains("openid", "profile", "email");

                    OAuth2ClientConfig.OAuth2ProvidersStatus status =
                            context.getBean(OAuth2ClientConfig.OAuth2ProvidersStatus.class);
                    assertThat(status.googleEnabled()).isTrue();
                    assertThat(status.googleAuthorizationUrl()).isEqualTo("/oauth2/authorization/google");
                });
    }
}
