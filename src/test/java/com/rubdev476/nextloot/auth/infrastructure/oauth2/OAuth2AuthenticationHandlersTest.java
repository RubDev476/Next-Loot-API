package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import com.rubdev476.nextloot.auth.application.IssueSessionUseCase;
import com.rubdev476.nextloot.auth.domain.IssuedSession;
import com.rubdev476.nextloot.auth.infrastructure.web.RefreshCookieHelper;
import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
import com.rubdev476.nextloot.user.application.ProvisionOAuthUserUseCase;
import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuth2AuthenticationHandlersTest {

    private static final String CALLBACK_URL = "http://localhost:3000/auth/callback";

    @Mock
    private ProvisionOAuthUserUseCase provisionOAuthUserUseCase;

    @Mock
    private IssueSessionUseCase issueSessionUseCase;

    @Mock
    private SecurityAuditPort securityAuditPort;

    private OAuth2AuthenticationSuccessHandler successHandler;
    private OAuth2AuthenticationFailureHandler failureHandler;

    @BeforeEach
    void setUp() {
        OAuthUserInfoExtractorRegistry registry =
                new OAuthUserInfoExtractorRegistry(List.of(new GoogleOAuthUserInfoExtractor()));
        RefreshCookieHelper cookieHelper = new RefreshCookieHelper("nextloot_refresh_token", false, "Lax");
        HttpCookieOAuth2AuthorizationRequestRepository authReqRepo =
                new HttpCookieOAuth2AuthorizationRequestRepository(
                        new ObjectMapper(),
                        "nextloot-handler-test-secret-minimum-32-bytes-ok",
                        false
                );

        successHandler = new OAuth2AuthenticationSuccessHandler(
                registry,
                provisionOAuthUserUseCase,
                issueSessionUseCase,
                cookieHelper,
                authReqRepo,
                securityAuditPort,
                CALLBACK_URL
        );
        failureHandler = new OAuth2AuthenticationFailureHandler(authReqRepo, securityAuditPort, CALLBACK_URL);
    }

    private OAuth2AuthenticationToken googleAuthToken() {
        DefaultOAuth2User principal = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of(
                        "sub", "google-sub-999",
                        "email", "newgamer@gmail.com",
                        "email_verified", true,
                        "name", "New Gamer",
                        "picture", "https://lh3.googleusercontent.com/pic.png"
                ),
                "sub"
        );
        return new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google");
    }

    @Test
    void onAuthenticationSuccess_setsHttpOnlyCookieAndRedirectsWithoutTokensInUrl() throws Exception {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "google-sub-999", "newgamer@gmail.com", "New Gamer", null
        ));
        IssuedSession session = new IssuedSession("secret-jwt-access", 900L, "secret-opaque-refresh", 604_800L, user);

        when(provisionOAuthUserUseCase.execute(any(OAuthUserProfile.class))).thenReturn(user);
        when(issueSessionUseCase.execute(eq(user), any(), any(), eq("OAUTH2_GOOGLE"))).thenReturn(session);

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse res = new MockHttpServletResponse();

        successHandler.onAuthenticationSuccess(req, res, googleAuthToken());

        assertThat(res.getRedirectedUrl())
                .isEqualTo(CALLBACK_URL + "?status=success&profileCompleted=false")
                .doesNotContain("secret-jwt-access")
                .doesNotContain("secret-opaque-refresh");

        List<String> setCookies = res.getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).anyMatch(c -> c.contains("nextloot_refresh_token=secret-opaque-refresh")
                && c.contains("HttpOnly") && c.contains("Path=/api/v1/auth"));
        assertThat(setCookies).anyMatch(c -> c.contains("nextloot_oauth2_auth_req=") && c.contains("Max-Age=0"));
    }

    @Test
    void onAuthenticationSuccess_redirectsWithProviderConflict_whenEmailBelongsToAnotherProvider() throws Exception {
        when(provisionOAuthUserUseCase.execute(any(OAuthUserProfile.class)))
                .thenThrow(new ConflictException("Ya existe una cuenta con otro proveedor"));

        MockHttpServletResponse res = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), res, googleAuthToken());

        assertThat(res.getRedirectedUrl()).isEqualTo(CALLBACK_URL + "?status=error&error=account_provider_conflict");
        verify(securityAuditPort).record(isNull(), eq(SecurityAuditEventType.LOGIN_FAILED), any(), any());
    }

    @Test
    void onAuthenticationSuccess_redirectsWithAccountDisabled_whenUserDisabled() throws Exception {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "google-sub-999", "newgamer@gmail.com", "New Gamer", null
        ));
        when(provisionOAuthUserUseCase.execute(any(OAuthUserProfile.class))).thenReturn(user);
        when(issueSessionUseCase.execute(eq(user), any(), any(), eq("OAUTH2_GOOGLE")))
                .thenThrow(new ForbiddenOperationException("Tu cuenta está deshabilitada"));

        MockHttpServletResponse res = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), res, googleAuthToken());

        assertThat(res.getRedirectedUrl()).isEqualTo(CALLBACK_URL + "?status=error&error=account_disabled");
        verify(securityAuditPort).record(isNull(), eq(SecurityAuditEventType.LOGIN_FAILED), any(), any());
    }

    @Test
    void onAuthenticationFailure_sanitizesRawProviderErrorAndAudits() throws Exception {
        OAuth2AuthenticationException rawGoogleFailure = new OAuth2AuthenticationException(
                new OAuth2Error("invalid_client_secret_xyz", "Raw Google secret error", null)
        );
        MockHttpServletResponse res = new MockHttpServletResponse();

        failureHandler.onAuthenticationFailure(new MockHttpServletRequest(), res, rawGoogleFailure);

        assertThat(res.getRedirectedUrl()).isEqualTo(CALLBACK_URL + "?status=error&error=oauth_failed");
        assertThat(res.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        verify(securityAuditPort).record(isNull(), eq(SecurityAuditEventType.LOGIN_FAILED), any(), any());
    }

    @Test
    void onAuthenticationFailure_preservesWhitelistedAccessDeniedCode() throws Exception {
        OAuth2AuthenticationException denied = new OAuth2AuthenticationException(
                new OAuth2Error("access_denied", "User canceled Google consent", null)
        );
        MockHttpServletResponse res = new MockHttpServletResponse();

        failureHandler.onAuthenticationFailure(new MockHttpServletRequest(), res, denied);

        assertThat(res.getRedirectedUrl()).isEqualTo(CALLBACK_URL + "?status=error&error=access_denied");
    }
}
