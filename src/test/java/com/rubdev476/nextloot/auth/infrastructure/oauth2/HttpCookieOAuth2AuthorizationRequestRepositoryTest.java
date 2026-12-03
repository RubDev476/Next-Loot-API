package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class HttpCookieOAuth2AuthorizationRequestRepositoryTest {

    private static final String TEST_SECRET = "nextloot-oauth2-cookie-hmac-test-secret-at-least-32-bytes";

    private final HttpCookieOAuth2AuthorizationRequestRepository repository =
            new HttpCookieOAuth2AuthorizationRequestRepository(new ObjectMapper(), TEST_SECRET, false);

    private OAuth2AuthorizationRequest sampleRequest() {
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .clientId("google-client-id")
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .scopes(Set.of("openid", "profile", "email"))
                .state("csrf-state-xyz")
                .additionalParameters(Map.of("nonce", "oidc-nonce-123"))
                .attributes(Map.of("registration_id", "google"))
                .build();
    }

    @Test
    void saveAndLoad_roundTripsSignedCookieWithoutHttpSession() {
        MockHttpServletRequest saveReq = new MockHttpServletRequest();
        MockHttpServletResponse saveRes = new MockHttpServletResponse();

        repository.saveAuthorizationRequest(sampleRequest(), saveReq, saveRes);

        String setCookieHeader = saveRes.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookieHeader)
                .contains(HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTH_REQUEST_COOKIE + "=")
                .contains("HttpOnly")
                .contains("SameSite=Lax");

        String cookieValue = extractCookieValue(setCookieHeader);
        MockHttpServletRequest callbackReq = new MockHttpServletRequest();
        callbackReq.setCookies(new Cookie(
                HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTH_REQUEST_COOKIE,
                cookieValue
        ));

        OAuth2AuthorizationRequest restored = repository.loadAuthorizationRequest(callbackReq);

        assertThat(restored).isNotNull();
        assertThat(restored.getState()).isEqualTo("csrf-state-xyz");
        assertThat(restored.getClientId()).isEqualTo("google-client-id");
        assertThat(restored.getScopes()).containsExactlyInAnyOrder("openid", "profile", "email");
        assertThat(restored.getAdditionalParameters()).containsEntry("nonce", "oidc-nonce-123");
        assertThat(restored.getAttributes()).containsEntry("registration_id", "google");
    }

    @Test
    void loadAuthorizationRequest_returnsNull_whenSignedCookieTampered() {
        MockHttpServletResponse saveRes = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(sampleRequest(), new MockHttpServletRequest(), saveRes);

        String validValue = extractCookieValue(saveRes.getHeader(HttpHeaders.SET_COOKIE));
        String tamperedValue = "X" + validValue.substring(1);

        MockHttpServletRequest tamperedReq = new MockHttpServletRequest();
        tamperedReq.setCookies(new Cookie(
                HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTH_REQUEST_COOKIE,
                tamperedValue
        ));

        assertThat(repository.loadAuthorizationRequest(tamperedReq)).isNull();
    }

    @Test
    void removeAuthorizationRequest_clearsCookieWithMaxAgeZero() {
        MockHttpServletResponse saveRes = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(sampleRequest(), new MockHttpServletRequest(), saveRes);
        String validValue = extractCookieValue(saveRes.getHeader(HttpHeaders.SET_COOKIE));

        MockHttpServletRequest callbackReq = new MockHttpServletRequest();
        callbackReq.setCookies(new Cookie(
                HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTH_REQUEST_COOKIE,
                validValue
        ));
        MockHttpServletResponse callbackRes = new MockHttpServletResponse();

        OAuth2AuthorizationRequest removed = repository.removeAuthorizationRequest(callbackReq, callbackRes);

        assertThat(removed).isNotNull();
        assertThat(callbackRes.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
    }

    private static String extractCookieValue(String setCookieHeader) {
        String pair = setCookieHeader.split(";")[0];
        return pair.substring(pair.indexOf('=') + 1);
    }
}
