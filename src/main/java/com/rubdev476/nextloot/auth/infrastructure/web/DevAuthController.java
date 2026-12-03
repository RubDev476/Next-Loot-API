package com.rubdev476.nextloot.auth.infrastructure.web;

import com.rubdev476.nextloot.auth.application.AuthSessionView;
import com.rubdev476.nextloot.auth.application.IssueSessionUseCase;
import com.rubdev476.nextloot.auth.domain.IssuedSession;
import com.rubdev476.nextloot.shared.infrastructure.web.ApiResponse;
import com.rubdev476.nextloot.shared.infrastructure.web.ClientIpResolver;
import com.rubdev476.nextloot.user.application.ProvisionOAuthUserUseCase;
import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Development-only Inbound REST Adapter annotated strictly with {@code @Profile("dev")}
 * (never loaded as a Spring bean in {@code prod} — OWASP API8).
 * Allows local Swagger testing of the complete real JWT + HttpOnly Refresh Token rotation
 * + onboarding flow without needing external Google OAuth 2.0 credentials yet.
 * Calls the exact same {@link IssueSessionUseCase} that Google OAuth 2.0 will invoke in Step 5.
 */
@RestController
@Profile("dev")
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth (Dev Only)", description = "Inicio de sesión simulado exclusivo del perfil dev (deshabilitado en prod)")
public class DevAuthController {

    private final UserRepositoryPort userRepository;
    private final ProvisionOAuthUserUseCase provisionOAuthUserUseCase;
    private final IssueSessionUseCase issueSessionUseCase;
    private final RefreshCookieHelper cookieHelper;

    /**
     * Creates the dev auth controller with constructor-injected ports and use cases.
     *
     * @param userRepository            user lookup port for seeded accounts.
     * @param provisionOAuthUserUseCase OAuth provisioning use case for simulating first-time signups.
     * @param issueSessionUseCase       shared session issuance use case.
     * @param cookieHelper              HttpOnly refresh cookie builder.
     */
    public DevAuthController(
            UserRepositoryPort userRepository,
            ProvisionOAuthUserUseCase provisionOAuthUserUseCase,
            IssueSessionUseCase issueSessionUseCase,
            RefreshCookieHelper cookieHelper
    ) {
        this.userRepository = userRepository;
        this.provisionOAuthUserUseCase = provisionOAuthUserUseCase;
        this.issueSessionUseCase = issueSessionUseCase;
        this.cookieHelper = cookieHelper;
    }

    /**
     * Issues a real 15-minute Access JWT and 7-day {@code HttpOnly} Refresh Token cookie for
     * either an existing seeded user or a freshly simulated Google OAuth signup.
     *
     * @param body     validated email (and optional name for new simulated users).
     * @param request  incoming HTTP request.
     * @param response outgoing HTTP response receiving the {@code Set-Cookie} header.
     * @return standardized {@link ApiResponse} wrapping {@link AuthSessionView}.
     */
    @PostMapping("/dev-login")
    @Operation(
            summary = "Iniciar sesión en desarrollo (@Profile('dev'))",
            description = "Emite un Access Token JWT real (15 min) y una cookie HttpOnly de Refresh Token (7 días) "
                    + "usando el mismo IssueSessionUseCase de OAuth 2.0. Usa el correo de un usuario sembrado "
                    + "(ej. contacto@nexustech.io, alex.modder@gmail.com) o uno nuevo para probar onboarding."
    )
    public ResponseEntity<ApiResponse<AuthSessionView>> devLogin(
            @Valid @RequestBody DevLoginRequest body,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String normalizedEmail = body.email().trim().toLowerCase();

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseGet(() -> {
                    String displayName = (body.name() != null && !body.name().isBlank())
                            ? body.name().trim()
                            : normalizedEmail.substring(0, normalizedEmail.indexOf('@'));
                    return provisionOAuthUserUseCase.execute(new OAuthUserProfile(
                            AuthProvider.GOOGLE,
                            "dev-google-" + normalizedEmail,
                            normalizedEmail,
                            displayName,
                            null
                    ));
                });

        String clientIp = ClientIpResolver.resolve(request);
        String userAgent = request.getHeader(HttpHeaders.USER_AGENT);

        IssuedSession session = issueSessionUseCase.execute(user, clientIp, userAgent, "DEV_LOGIN");
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                cookieHelper.buildRefreshCookie(session.rawRefreshToken(), session.refreshTokenMaxAgeSeconds()).toString()
        );

        return ResponseEntity.ok(ApiResponse.ok(
                "Sesión iniciada exitosamente",
                request.getRequestURI(),
                AuthSessionView.from(session)
        ));
    }
}
