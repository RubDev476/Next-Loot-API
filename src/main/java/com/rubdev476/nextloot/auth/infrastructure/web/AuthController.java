package com.rubdev476.nextloot.auth.infrastructure.web;

import com.rubdev476.nextloot.auth.application.AuthSessionView;
import com.rubdev476.nextloot.auth.application.LogoutUseCase;
import com.rubdev476.nextloot.auth.application.RefreshSessionUseCase;
import com.rubdev476.nextloot.auth.domain.AuthenticatedPrincipal;
import com.rubdev476.nextloot.auth.domain.IssuedSession;
import com.rubdev476.nextloot.auth.infrastructure.oauth2.OAuth2ClientConfig;
import com.rubdev476.nextloot.shared.domain.UnauthorizedException;
import com.rubdev476.nextloot.shared.infrastructure.web.ApiResponse;
import com.rubdev476.nextloot.shared.infrastructure.web.ClientIpResolver;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.UUID;

/**
 * Inbound REST Adapter (Hexagonal Architecture) exposing authentication provider discovery,
 * session refresh, and logout endpoints under {@code /api/v1/auth}. Manages the {@code HttpOnly}
 * refresh cookie lifecycle while delegating rotation, Reuse Detection, and revocation to
 * application use cases.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Proveedores OAuth 2.0, gestión de sesiones JWT, rotación de Refresh Token (HttpOnly) y cierre de sesión")
public class AuthController {

    private final RefreshSessionUseCase refreshSessionUseCase;
    private final LogoutUseCase logoutUseCase;
    private final RefreshCookieHelper cookieHelper;
    private final OAuth2ClientConfig.OAuth2ProvidersStatus oauth2ProvidersStatus;
    private final Environment environment;

    /**
     * Creates the auth controller with constructor-injected use cases, cookie helper, and provider status.
     *
     * @param refreshSessionUseCase rotating refresh token use case.
     * @param logoutUseCase         session revocation logout use case.
     * @param cookieHelper          HttpOnly cookie builder/extractor.
     * @param oauth2ProvidersStatus runtime status of configured OAuth 2.0 providers (Strategy + Fallback).
     * @param environment           Spring environment used to advertise {@code dev-login} only in {@code dev}.
     */
    public AuthController(
            RefreshSessionUseCase refreshSessionUseCase,
            LogoutUseCase logoutUseCase,
            RefreshCookieHelper cookieHelper,
            OAuth2ClientConfig.OAuth2ProvidersStatus oauth2ProvidersStatus,
            Environment environment
    ) {
        this.refreshSessionUseCase = refreshSessionUseCase;
        this.logoutUseCase = logoutUseCase;
        this.cookieHelper = cookieHelper;
        this.oauth2ProvidersStatus = oauth2ProvidersStatus;
        this.environment = environment;
    }

    /**
     * Returns which authentication methods are active in the current runtime environment
     * (Google OAuth 2.0 when credentials are configured, plus {@code dev-login} in development).
     *
     * @param request incoming HTTP request.
     * @return standardized {@link ApiResponse} wrapping {@link AuthProvidersView}.
     */
    @GetMapping("/providers")
    @Operation(
            summary = "Consultar proveedores de autenticación activos",
            description = "Indica al frontend si Google OAuth 2.0 está activo (y su URL de inicio) y si el fallback dev-login está habilitado."
    )
    public ResponseEntity<ApiResponse<AuthProvidersView>> getProviders(HttpServletRequest request) {
        boolean devLoginEnabled = environment.acceptsProfiles(Profiles.of("dev"));
        AuthProvidersView view = new AuthProvidersView(
                oauth2ProvidersStatus.googleEnabled(),
                oauth2ProvidersStatus.googleAuthorizationUrl(),
                devLoginEnabled
        );
        return ResponseEntity.ok(ApiResponse.ok(
                "Proveedores de autenticación obtenidos exitosamente",
                request.getRequestURI(),
                view
        ));
    }

    /**
     * Immutable DTO describing currently available login strategies for the frontend.
     *
     * @param googleEnabled          whether Google OAuth 2.0 login is enabled.
     * @param googleAuthorizationUrl endpoint to initiate Google OAuth 2.0 login (or {@code null}).
     * @param devLoginEnabled        whether {@code POST /api/v1/auth/dev-login} is active ({@code dev} only).
     */
    public record AuthProvidersView(
            boolean googleEnabled,
            String googleAuthorizationUrl,
            boolean devLoginEnabled
    ) {
    }

    /**
     * Rotates the {@code HttpOnly} Refresh Token cookie and returns a fresh 15-minute Access JWT.
     * Clears the cookie automatically whenever the incoming token is invalid, expired, or reused.
     *
     * @param request  incoming HTTP request carrying the {@code nextloot_refresh_token} cookie.
     * @param response outgoing HTTP response receiving the rotated {@code Set-Cookie} header.
     * @return standardized {@link ApiResponse} wrapping {@link AuthSessionView}.
     */
    @PostMapping("/refresh")
    @Operation(
            summary = "Rotar Refresh Token y emitir nuevo Access JWT",
            description = "Lee la cookie HttpOnly de Refresh Token, aplica rotación obligatoria con detección de reuso "
                    + "(revoca toda la familia si se reenvía un token ya usado) y devuelve un nuevo JWT de 15 minutos."
    )
    public ResponseEntity<ApiResponse<AuthSessionView>> refresh(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String rawRefreshToken = cookieHelper.extractRefreshToken(request).orElse(null);
        String clientIp = ClientIpResolver.resolve(request);
        String userAgent = request.getHeader(HttpHeaders.USER_AGENT);

        try {
            IssuedSession session = refreshSessionUseCase.execute(rawRefreshToken, clientIp, userAgent);
            response.addHeader(
                    HttpHeaders.SET_COOKIE,
                    cookieHelper.buildRefreshCookie(session.rawRefreshToken(), session.refreshTokenMaxAgeSeconds()).toString()
            );

            return ResponseEntity.ok(ApiResponse.ok(
                    "Sesión renovada exitosamente",
                    request.getRequestURI(),
                    AuthSessionView.from(session)
            ));
        } catch (UnauthorizedException ex) {
            // Clear stale or compromised cookie in the browser before propagating 401.
            response.addHeader(HttpHeaders.SET_COOKIE, cookieHelper.buildClearCookie().toString());
            throw ex;
        }
    }

    /**
     * Revokes the current session family in PostgreSQL and clears the {@code HttpOnly} Refresh Token cookie.
     *
     * @param request  incoming HTTP request (cookie and/or Bearer JWT).
     * @param response outgoing HTTP response receiving the clearing {@code Set-Cookie} header.
     * @return standardized HTTP 200 confirmation response.
     */
    @PostMapping("/logout")
    @Operation(
            summary = "Cerrar sesión y revocar Refresh Tokens",
            description = "Revoca la familia de Refresh Tokens en PostgreSQL y elimina la cookie HttpOnly del navegador."
    )
    public ResponseEntity<ApiResponse<Object>> logout(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String rawRefreshToken = cookieHelper.extractRefreshToken(request).orElse(null);
        UUID authenticatedUserId = extractAuthenticatedUserIdOrNull();
        String clientIp = ClientIpResolver.resolve(request);

        logoutUseCase.execute(rawRefreshToken, authenticatedUserId, clientIp);
        response.addHeader(HttpHeaders.SET_COOKIE, cookieHelper.buildClearCookie().toString());

        return ResponseEntity.ok(ApiResponse.ok(
                "Sesión cerrada exitosamente",
                request.getRequestURI(),
                Collections.emptyList()
        ));
    }

    private UUID extractAuthenticatedUserIdOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedPrincipal principal) {
            return principal.userId();
        }
        return null;
    }
}
