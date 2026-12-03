package com.rubdev476.nextloot.auth.application;

import com.rubdev476.nextloot.auth.domain.IssuedSession;
import com.rubdev476.nextloot.auth.domain.RefreshToken;
import com.rubdev476.nextloot.auth.domain.RefreshTokenRepositoryPort;
import com.rubdev476.nextloot.auth.domain.TokenServicePort;
import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
import com.rubdev476.nextloot.shared.domain.UnauthorizedException;
import com.rubdev476.nextloot.shared.infrastructure.observability.BusinessMetrics;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Application Use Case executing mandatory Refresh Token rotation and stolen-token Reuse Detection
 * ({@code POST /api/v1/auth/refresh} — OWASP API2 Broken Authentication defense).
 * <p>
 * When a previously rotated or revoked token is replayed, the entire {@code family_id} is
 * immediately revoked in an independent {@code REQUIRES_NEW} transaction, the incident is logged
 * into {@code security_audit_logs}, {@code nextloot.auth.refresh.reuse} is incremented, and
 * HTTP {@code 401 Unauthorized} is returned.
 */
@Service
public class RefreshSessionUseCase {

    private static final Logger log = LoggerFactory.getLogger(RefreshSessionUseCase.class);

    private final TokenServicePort tokenService;
    private final RefreshTokenRepositoryPort refreshTokenRepository;
    private final UserRepositoryPort userRepository;
    private final SecurityAuditPort securityAuditPort;
    private final BusinessMetrics businessMetrics;

    /**
     * Creates the use case with constructor-injected domain ports and observability facade.
     *
     * @param tokenService           cryptographic token service port.
     * @param refreshTokenRepository refresh token repository port.
     * @param userRepository         user repository port.
     * @param securityAuditPort      security audit port.
     * @param businessMetrics        Micrometer security metrics facade.
     */
    public RefreshSessionUseCase(
            TokenServicePort tokenService,
            RefreshTokenRepositoryPort refreshTokenRepository,
            UserRepositoryPort userRepository,
            SecurityAuditPort securityAuditPort,
            BusinessMetrics businessMetrics
    ) {
        this.tokenService = tokenService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.securityAuditPort = securityAuditPort;
        this.businessMetrics = businessMetrics;
    }

    /**
     * Validates and rotates an opaque refresh token cookie into a fresh Access JWT and successor Refresh Token.
     *
     * @param rawRefreshToken raw opaque refresh token read from the {@code HttpOnly} cookie.
     * @param ipAddress       originating client IP address.
     * @param userAgent       originating client User-Agent.
     * @return newly rotated {@link IssuedSession}.
     * @throws UnauthorizedException if the cookie is missing, unknown, expired, or reused.
     */
    @Transactional
    public IssuedSession execute(String rawRefreshToken, String ipAddress, String userAgent) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("No se encontró un token de actualización válido");
        }

        Instant now = Instant.now();
        String incomingHash = tokenService.hashRefreshToken(rawRefreshToken);

        RefreshToken existing = refreshTokenRepository.findByTokenHash(incomingHash)
                .orElseThrow(() -> new UnauthorizedException("Sesión inválida o expirada"));

        // OWASP API2 Reuse Detection: presenting an already rotated/revoked token compromises the entire family.
        if (existing.isReuseDetected()) {
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            businessMetrics.recordRefreshTokenReuse();
            securityAuditPort.record(
                    existing.getUserId(),
                    SecurityAuditEventType.REFRESH_TOKEN_REUSE_DETECTED,
                    ipAddress,
                    "Revoked entire session family=" + existing.getFamilyId() + " after replayed refresh token"
            );
            log.warn("SECURITY ALERT: Refresh token reuse detected for user={} family={} from ip={}",
                    existing.getUserId(), existing.getFamilyId(), ipAddress);
            throw new UnauthorizedException(
                    "Se detectó reutilización de sesión. Por seguridad, todas las sesiones vinculadas fueron revocadas"
            );
        }

        if (existing.isExpiredAt(now)) {
            existing.revoke(now);
            refreshTokenRepository.save(existing);
            throw new UnauthorizedException("Tu sesión ha expirado. Inicia sesión nuevamente");
        }

        User user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new UnauthorizedException("Sesión inválida"));
        user.assertEnabled();

        // Mandatory rotation: issue replacement under the same familyId and link replaced_by_hash.
        String nextRawRefreshToken = tokenService.generateOpaqueRefreshToken();
        String nextTokenHash = tokenService.hashRefreshToken(nextRawRefreshToken);
        Instant nextExpiresAt = now.plusSeconds(tokenService.getRefreshTokenTtlSeconds());

        existing.rotate(nextTokenHash, now);
        refreshTokenRepository.save(existing);

        RefreshToken replacement = RefreshToken.issue(
                user.getId(),
                nextTokenHash,
                existing.getFamilyId(),
                nextExpiresAt,
                ipAddress,
                userAgent,
                now
        );
        refreshTokenRepository.save(replacement);

        String freshAccessToken = tokenService.generateAccessToken(user);
        securityAuditPort.record(
                user.getId(),
                SecurityAuditEventType.REFRESH_ROTATED,
                ipAddress,
                "Rotated refresh token in family=" + existing.getFamilyId()
        );
        log.debug("Rotated refresh token for user={} family={}", user.getId(), existing.getFamilyId());

        return new IssuedSession(
                freshAccessToken,
                tokenService.getAccessTokenTtlSeconds(),
                nextRawRefreshToken,
                tokenService.getRefreshTokenTtlSeconds(),
                user
        );
    }
}
