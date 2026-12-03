package com.rubdev476.nextloot.auth.application;

import com.rubdev476.nextloot.auth.domain.RefreshToken;
import com.rubdev476.nextloot.auth.domain.RefreshTokenRepositoryPort;
import com.rubdev476.nextloot.auth.domain.TokenServicePort;
import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Application Use Case executing real server-side logout ({@code POST /api/v1/auth/logout}).
 * Revokes the entire session family referenced by the refresh cookie (or all active tokens
 * for the authenticated JWT principal when no cookie is present) and records an audit trail entry.
 */
@Service
public class LogoutUseCase {

    private static final Logger log = LoggerFactory.getLogger(LogoutUseCase.class);

    private final TokenServicePort tokenService;
    private final RefreshTokenRepositoryPort refreshTokenRepository;
    private final SecurityAuditPort securityAuditPort;

    /**
     * Creates the use case with constructor-injected outbound ports.
     *
     * @param tokenService           cryptographic token hashing port.
     * @param refreshTokenRepository refresh token persistence port.
     * @param securityAuditPort      security audit logging port.
     */
    public LogoutUseCase(
            TokenServicePort tokenService,
            RefreshTokenRepositoryPort refreshTokenRepository,
            SecurityAuditPort securityAuditPort
    ) {
        this.tokenService = tokenService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.securityAuditPort = securityAuditPort;
    }

    /**
     * Revokes active refresh tokens associated with the current cookie or Bearer session.
     * Idempotent by design: calling logout with an already-expired or absent cookie succeeds cleanly.
     *
     * @param rawRefreshToken     raw opaque refresh token from cookie (nullable).
     * @param authenticatedUserId authenticated user UUID from Bearer JWT, if present (nullable).
     * @param ipAddress           originating client IP address.
     */
    @Transactional
    public void execute(String rawRefreshToken, UUID authenticatedUserId, String ipAddress) {
        Instant now = Instant.now();

        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String hash = tokenService.hashRefreshToken(rawRefreshToken);
            Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash(hash);
            if (found.isPresent()) {
                RefreshToken token = found.get();
                refreshTokenRepository.revokeFamily(token.getFamilyId(), now);
                securityAuditPort.record(
                        token.getUserId(),
                        SecurityAuditEventType.LOGOUT,
                        ipAddress,
                        "Logged out and revoked session family=" + token.getFamilyId()
                );
                log.info("Logged out user={} (revoked family={})", token.getUserId(), token.getFamilyId());
                return;
            }
        }

        if (authenticatedUserId != null) {
            refreshTokenRepository.revokeAllByUserId(authenticatedUserId, now);
            securityAuditPort.record(
                    authenticatedUserId,
                    SecurityAuditEventType.LOGOUT,
                    ipAddress,
                    "Logged out via Bearer JWT (revoked all active refresh tokens)"
            );
            log.info("Logged out user={} via Bearer JWT", authenticatedUserId);
        }
    }
}
