package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import com.rubdev476.nextloot.auth.application.IssueSessionUseCase;
import com.rubdev476.nextloot.auth.domain.IssuedSession;
import com.rubdev476.nextloot.auth.infrastructure.web.RefreshCookieHelper;
import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
import com.rubdev476.nextloot.shared.infrastructure.web.ClientIpResolver;
import com.rubdev476.nextloot.user.application.ProvisionOAuthUserUseCase;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;

/**
 * Inbound OAuth 2.0 Authentication Success Handler connecting Spring Security's external
 * login callback to our Hexagonal Application Core ({@link ProvisionOAuthUserUseCase} +
 * {@link IssueSessionUseCase}).
 * <p>
 * Security design (OWASP API2): NEVER places JWTs or Refresh Tokens in the redirect URL query
 * string (which would leak into browser history, proxy logs, and {@code Referer} headers).
 * Instead, sets the {@code HttpOnly} Refresh Token cookie directly on the HTTP redirect response
 * so the frontend callback page immediately exchanges it via {@code POST /api/v1/auth/refresh}
 * to obtain an in-memory Access JWT.
 */
@Component
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(OAuth2AuthenticationSuccessHandler.class);

    private final OAuthUserInfoExtractorRegistry extractorRegistry;
    private final ProvisionOAuthUserUseCase provisionOAuthUserUseCase;
    private final IssueSessionUseCase issueSessionUseCase;
    private final RefreshCookieHelper cookieHelper;
    private final HttpCookieOAuth2AuthorizationRequestRepository authRequestRepository;
    private final SecurityAuditPort securityAuditPort;
    private final String frontendCallbackUrl;

    /**
     * Creates the OAuth 2.0 success handler with constructor-injected dependencies.
     *
     * @param extractorRegistry         provider strategy selector (Google, future Facebook).
     * @param provisionOAuthUserUseCase domain user provisioning use case.
     * @param issueSessionUseCase       shared session issuance use case.
     * @param cookieHelper              HttpOnly refresh cookie builder.
     * @param authRequestRepository     stateless OAuth2 state cookie repository.
     * @param securityAuditPort         security audit port for failed login edge cases.
     * @param frontendCallbackUrl       whitelisted frontend redirect URI (no open redirect allowed).
     */
    public OAuth2AuthenticationSuccessHandler(
            OAuthUserInfoExtractorRegistry extractorRegistry,
            ProvisionOAuthUserUseCase provisionOAuthUserUseCase,
            IssueSessionUseCase issueSessionUseCase,
            RefreshCookieHelper cookieHelper,
            HttpCookieOAuth2AuthorizationRequestRepository authRequestRepository,
            SecurityAuditPort securityAuditPort,
            @Value("${nextloot.security.oauth2.frontend-callback-url:http://localhost:3000/auth/callback}")
            String frontendCallbackUrl
    ) {
        this.extractorRegistry = extractorRegistry;
        this.provisionOAuthUserUseCase = provisionOAuthUserUseCase;
        this.issueSessionUseCase = issueSessionUseCase;
        this.cookieHelper = cookieHelper;
        this.authRequestRepository = authRequestRepository;
        this.securityAuditPort = securityAuditPort;
        this.frontendCallbackUrl = frontendCallbackUrl;
    }

    /**
     * Provisions/updates the OAuth user, issues a rotating Refresh Token cookie, clears temporary
     * OAuth state, and redirects cleanly to the whitelisted frontend callback URL.
     *
     * @param request        completed OAuth 2.0 callback HTTP request.
     * @param response       HTTP redirect response.
     * @param authentication authenticated {@link OAuth2AuthenticationToken}.
     * @throws IOException if sending the redirect fails.
     */
    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) throws IOException {
        authRequestRepository.clearAuthorizationRequestCookie(response);
        String clientIp = ClientIpResolver.resolve(request);
        String userAgent = request.getHeader(HttpHeaders.USER_AGENT);

        if (!(authentication instanceof OAuth2AuthenticationToken oauthToken)) {
            redirectWithError(response, "oauth_failed");
            return;
        }

        String registrationId = oauthToken.getAuthorizedClientRegistrationId();

        try {
            OAuthUserProfile profile = extractorRegistry.extract(registrationId, oauthToken.getPrincipal());
            User user = provisionOAuthUserUseCase.execute(profile);
            IssuedSession session = issueSessionUseCase.execute(
                    user,
                    clientIp,
                    userAgent,
                    "OAUTH2_" + profile.provider().name()
            );

            response.addHeader(
                    HttpHeaders.SET_COOKIE,
                    cookieHelper.buildRefreshCookie(
                            session.rawRefreshToken(),
                            session.refreshTokenMaxAgeSeconds()
                    ).toString()
            );

            String targetUrl = UriComponentsBuilder.fromUriString(frontendCallbackUrl)
                    .queryParam("status", "success")
                    .queryParam("profileCompleted", user.isProfileCompleted())
                    .build(true)
                    .toUriString();

            log.info("OAuth2 login succeeded via provider={} for user={} (profileCompleted={})",
                    registrationId, user.getId(), user.isProfileCompleted());
            response.sendRedirect(targetUrl);
        } catch (ConflictException ex) {
            securityAuditPort.record(null, SecurityAuditEventType.LOGIN_FAILED, clientIp,
                    "OAuth2 provider email collision for registrationId=" + registrationId);
            redirectWithError(response, "account_provider_conflict");
        } catch (ForbiddenOperationException ex) {
            securityAuditPort.record(null, SecurityAuditEventType.LOGIN_FAILED, clientIp,
                    "OAuth2 login rejected for disabled account on registrationId=" + registrationId);
            redirectWithError(response, "account_disabled");
        } catch (OAuth2AuthenticationException ex) {
            String errorCode = ex.getError() != null && ex.getError().getErrorCode() != null
                    ? ex.getError().getErrorCode()
                    : "oauth_failed";
            securityAuditPort.record(null, SecurityAuditEventType.LOGIN_FAILED, clientIp,
                    "OAuth2 claim validation failed (" + errorCode + ") for registrationId=" + registrationId);
            redirectWithError(response, errorCode);
        } catch (RuntimeException ex) {
            log.error("Unexpected error during OAuth2 success handling for provider={}", registrationId, ex);
            securityAuditPort.record(null, SecurityAuditEventType.LOGIN_FAILED, clientIp,
                    "Unexpected OAuth2 provisioning failure for registrationId=" + registrationId);
            redirectWithError(response, "oauth_failed");
        }
    }

    private void redirectWithError(HttpServletResponse response, String errorCode) throws IOException {
        String targetUrl = UriComponentsBuilder.fromUriString(frontendCallbackUrl)
                .queryParam("status", "error")
                .queryParam("error", errorCode)
                .build(true)
                .toUriString();
        response.sendRedirect(targetUrl);
    }
}
