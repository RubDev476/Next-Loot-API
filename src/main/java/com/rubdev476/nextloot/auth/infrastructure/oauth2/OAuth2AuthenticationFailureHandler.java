package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
import com.rubdev476.nextloot.shared.infrastructure.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Set;

/**
 * OAuth 2.0 Authentication Failure Handler that clears temporary state cookies, records
 * a sanitized {@link SecurityAuditEventType#LOGIN_FAILED} audit log, and redirects the browser
 * to the whitelisted frontend callback with a safe error code (never exposing raw Google
 * credentials, tokens, or internal exception details).
 */
@Component
public class OAuth2AuthenticationFailureHandler implements AuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(OAuth2AuthenticationFailureHandler.class);

    private static final Set<String> SAFE_CLIENT_ERROR_CODES = Set.of(
            "access_denied",
            "email_not_verified",
            "account_provider_conflict",
            "account_disabled",
            "authorization_request_not_found"
    );

    private final HttpCookieOAuth2AuthorizationRequestRepository authRequestRepository;
    private final SecurityAuditPort securityAuditPort;
    private final String frontendCallbackUrl;

    /**
     * Creates the failure handler with constructor-injected dependencies.
     *
     * @param authRequestRepository stateless OAuth2 state cookie repository.
     * @param securityAuditPort     security audit logging port.
     * @param frontendCallbackUrl   whitelisted frontend callback URL.
     */
    public OAuth2AuthenticationFailureHandler(
            HttpCookieOAuth2AuthorizationRequestRepository authRequestRepository,
            SecurityAuditPort securityAuditPort,
            @Value("${nextloot.security.oauth2.frontend-callback-url:http://localhost:3000/auth/callback}")
            String frontendCallbackUrl
    ) {
        this.authRequestRepository = authRequestRepository;
        this.securityAuditPort = securityAuditPort;
        this.frontendCallbackUrl = frontendCallbackUrl;
    }

    /**
     * Sanitizes OAuth 2.0 authentication failures and redirects safely to the frontend callback.
     *
     * @param request   failed OAuth 2.0 callback HTTP request.
     * @param response  outgoing redirect response.
     * @param exception Spring Security authentication exception.
     * @throws IOException if sending the redirect fails.
     */
    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception
    ) throws IOException {
        authRequestRepository.clearAuthorizationRequestCookie(response);
        String clientIp = ClientIpResolver.resolve(request);
        String safeErrorCode = resolveSafeErrorCode(exception);

        log.warn("OAuth2 authentication failed (code={}) from ip={}", safeErrorCode, clientIp);
        securityAuditPort.record(
                null,
                SecurityAuditEventType.LOGIN_FAILED,
                clientIp,
                "OAuth2 login failed with code=" + safeErrorCode
        );

        String targetUrl = UriComponentsBuilder.fromUriString(frontendCallbackUrl)
                .queryParam("status", "error")
                .queryParam("error", safeErrorCode)
                .build(true)
                .toUriString();
        response.sendRedirect(targetUrl);
    }

    private String resolveSafeErrorCode(AuthenticationException exception) {
        if (exception instanceof OAuth2AuthenticationException oauthEx
                && oauthEx.getError() != null
                && oauthEx.getError().getErrorCode() != null) {
            String rawCode = oauthEx.getError().getErrorCode();
            if (SAFE_CLIENT_ERROR_CODES.contains(rawCode)) {
                return rawCode;
            }
        }
        return "oauth_failed";
    }
}
