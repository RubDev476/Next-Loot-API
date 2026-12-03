package com.rubdev476.nextloot.auth.application;

import com.rubdev476.nextloot.auth.domain.IssuedSession;
import com.rubdev476.nextloot.auth.domain.RefreshToken;
import com.rubdev476.nextloot.auth.domain.RefreshTokenRepositoryPort;
import com.rubdev476.nextloot.auth.domain.TokenServicePort;
import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
import com.rubdev476.nextloot.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Shared Application Use Case issuing a fresh authentication session (15-minute Access JWT +
 * 7-day rotating SHA-256 hashed Refresh Token in a new session family).
 * Designed as the single session-issuance entry point shared by {@code dev-login} (Step 4)
 * and external OAuth 2.0 providers (Google in Step 5, Facebook in the future).
 */
@Service
public class IssueSessionUseCase {

    private static final Logger log = LoggerFactory.getLogger(IssueSessionUseCase.class);

    private final TokenServicePort tokenService;
    private final RefreshTokenRepositoryPort refreshTokenRepository;
    private final SecurityAuditPort securityAuditPort;

    /**
     * Creates the use case with constructor-injected outbound ports.
     *
     * @param tokenService           cryptographic JWT and opaque refresh-token port.
     * @param refreshTokenRepository refresh token persistence port.
     * @param securityAuditPort      security audit logging port.
     */
    public IssueSessionUseCase(
            TokenServicePort tokenService,
            RefreshTokenRepositoryPort refreshTokenRepository,
            SecurityAuditPort securityAuditPort
    ) {
        this.tokenService = tokenService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.securityAuditPort = securityAuditPort;
    }

    /**
     * Issues a new Access JWT and persists a hashed opaque Refresh Token under a new family ID.
     *
     * @param user      authenticated domain user aggregate.
     * @param ipAddress originating client IP address (nullable).
     * @param userAgent originating client User-Agent (nullable).
     * @param source    login channel label for audit logs (e.g. {@code DEV_LOGIN}, {@code GOOGLE_OAUTH2}).
     * @return immutable {@link IssuedSession} containing JWT + raw refresh token for the {@code HttpOnly} cookie.
     */
    @Transactional
    public IssuedSession execute(User user, String ipAddress, String userAgent, String source) {
        user.assertEnabled();

        Instant now = Instant.now();
        String accessToken = tokenService.generateAccessToken(user);
        String rawRefreshToken = tokenService.generateOpaqueRefreshToken();
        String tokenHash = tokenService.hashRefreshToken(rawRefreshToken);
        UUID familyId = UUID.randomUUID();
        Instant expiresAt = now.plusSeconds(tokenService.getRefreshTokenTtlSeconds());

        RefreshToken refreshToken = RefreshToken.issue(
                user.getId(),
                tokenHash,
                familyId,
                expiresAt,
                ipAddress,
                userAgent,
                now
        );
        refreshTokenRepository.save(refreshToken);

        securityAuditPort.record(
                user.getId(),
                SecurityAuditEventType.LOGIN_SUCCESS,
                ipAddress,
                "Session issued via " + source + " (family=" + familyId + ")"
        );
        log.info("Issued new session for user={} via {} (family={})", user.getId(), source, familyId);

        return new IssuedSession(
                accessToken,
                tokenService.getAccessTokenTtlSeconds(),
                rawRefreshToken,
                tokenService.getRefreshTokenTtlSeconds(),
                user
        );
    }
}
