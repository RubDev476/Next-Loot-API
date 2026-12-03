package com.rubdev476.nextloot.auth.application;

import com.rubdev476.nextloot.auth.domain.IssuedSession;
import com.rubdev476.nextloot.auth.domain.RefreshToken;
import com.rubdev476.nextloot.auth.domain.RefreshTokenRepositoryPort;
import com.rubdev476.nextloot.auth.domain.TokenServicePort;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
import com.rubdev476.nextloot.shared.domain.UnauthorizedException;
import com.rubdev476.nextloot.shared.infrastructure.observability.BusinessMetrics;
import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import com.rubdev476.nextloot.user.domain.UserType;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthUseCasesTest {

    @Mock
    private TokenServicePort tokenService;

    @Mock
    private RefreshTokenRepositoryPort refreshTokenRepository;

    @Mock
    private UserRepositoryPort userRepository;

    @Mock
    private SecurityAuditPort securityAuditPort;

    private SimpleMeterRegistry meterRegistry;
    private BusinessMetrics businessMetrics;

    private IssueSessionUseCase issueSessionUseCase;
    private RefreshSessionUseCase refreshSessionUseCase;
    private LogoutUseCase logoutUseCase;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        businessMetrics = new BusinessMetrics(meterRegistry);
        issueSessionUseCase = new IssueSessionUseCase(tokenService, refreshTokenRepository, securityAuditPort);
        refreshSessionUseCase = new RefreshSessionUseCase(
                tokenService, refreshTokenRepository, userRepository, securityAuditPort, businessMetrics
        );
        logoutUseCase = new LogoutUseCase(tokenService, refreshTokenRepository, securityAuditPort);
    }

    private User activeUser() {
        return User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-1", "player@nextloot.io", "Player One", null
        ));
    }

    private User disabledUser() {
        Instant now = Instant.now();
        return User.reconstitute(
                UUID.randomUUID(), AuthProvider.GOOGLE, "sub-2", "Disabled", "disabled@nextloot.io",
                null, null, false, UserType.PARTICULAR, null, false, true, false,
                EnumSet.of(Role.ROLE_USER), now, now
        );
    }

    @Test
    void issueSession_persistsHashedTokenAndAuditsLogin_whenUserEnabled() {
        User user = activeUser();
        when(tokenService.generateAccessToken(user)).thenReturn("jwt-access-1");
        when(tokenService.generateOpaqueRefreshToken()).thenReturn("raw-refresh-1");
        when(tokenService.hashRefreshToken("raw-refresh-1")).thenReturn("hash-1");
        when(tokenService.getAccessTokenTtlSeconds()).thenReturn(900L);
        when(tokenService.getRefreshTokenTtlSeconds()).thenReturn(604_800L);

        IssuedSession session = issueSessionUseCase.execute(user, "127.0.0.1", "JUnit", "DEV_LOGIN");

        assertThat(session.accessToken()).isEqualTo("jwt-access-1");
        assertThat(session.rawRefreshToken()).isEqualTo("raw-refresh-1");

        ArgumentCaptor<RefreshToken> tokenCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(tokenCaptor.capture());
        assertThat(tokenCaptor.getValue().getTokenHash()).isEqualTo("hash-1");
        assertThat(tokenCaptor.getValue().getUserId()).isEqualTo(user.getId());

        verify(securityAuditPort).record(
                eq(user.getId()), eq(SecurityAuditEventType.LOGIN_SUCCESS), eq("127.0.0.1"), any(String.class)
        );
    }

    @Test
    void issueSession_throwsForbidden_whenUserDisabled() {
        User disabled = disabledUser();

        assertThatThrownBy(() -> issueSessionUseCase.execute(disabled, "127.0.0.1", "JUnit", "DEV_LOGIN"))
                .isInstanceOf(ForbiddenOperationException.class);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refreshSession_rotatesTokenInSameFamily_whenValidActiveCookiePresented() {
        User user = activeUser();
        UUID familyId = UUID.randomUUID();
        Instant now = Instant.now();
        RefreshToken current = RefreshToken.issue(
                user.getId(), "hash-1", familyId, now.plusSeconds(3600), "127.0.0.1", "UA", now
        );

        when(tokenService.hashRefreshToken("raw-1")).thenReturn("hash-1");
        when(refreshTokenRepository.findByTokenHash("hash-1")).thenReturn(Optional.of(current));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(tokenService.generateOpaqueRefreshToken()).thenReturn("raw-2");
        when(tokenService.hashRefreshToken("raw-2")).thenReturn("hash-2");
        when(tokenService.getRefreshTokenTtlSeconds()).thenReturn(604_800L);
        when(tokenService.getAccessTokenTtlSeconds()).thenReturn(900L);
        when(tokenService.generateAccessToken(user)).thenReturn("jwt-access-2");

        IssuedSession rotated = refreshSessionUseCase.execute("raw-1", "127.0.0.1", "UA");

        assertThat(rotated.accessToken()).isEqualTo("jwt-access-2");
        assertThat(rotated.rawRefreshToken()).isEqualTo("raw-2");
        assertThat(current.getRevokedAt()).isNotNull();
        assertThat(current.isReuseDetected()).isTrue();
        assertThat(current.getReplacedByHash()).isEqualTo("hash-2");

        ArgumentCaptor<RefreshToken> savedCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository, times(2)).save(savedCaptor.capture());
        List<RefreshToken> saved = savedCaptor.getAllValues();
        assertThat(saved.get(1).getFamilyId()).isEqualTo(familyId);
        assertThat(saved.get(1).getTokenHash()).isEqualTo("hash-2");
        verify(securityAuditPort).record(
                eq(user.getId()), eq(SecurityAuditEventType.REFRESH_ROTATED), eq("127.0.0.1"), any(String.class)
        );
    }

    @Test
    void refreshSession_revokesEntireFamilyAuditsAndIncrementsMetric_whenRotatedTokenReplayed() {
        User user = activeUser();
        UUID familyId = UUID.randomUUID();
        Instant now = Instant.now();
        RefreshToken alreadyRotated = RefreshToken.reconstitute(
                UUID.randomUUID(), user.getId(), "hash-old", familyId,
                now.plusSeconds(3600), now.minusSeconds(10), "hash-new",
                "127.0.0.1", "UA", now.minusSeconds(60)
        );

        when(tokenService.hashRefreshToken("raw-old")).thenReturn("hash-old");
        when(refreshTokenRepository.findByTokenHash("hash-old")).thenReturn(Optional.of(alreadyRotated));

        assertThatThrownBy(() -> refreshSessionUseCase.execute("raw-old", "10.0.0.99", "Attacker-UA"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("reutilización");

        verify(refreshTokenRepository).revokeFamily(eq(familyId), any(Instant.class));
        assertThat(meterRegistry.get("nextloot.auth.refresh.reuse").counter().count()).isEqualTo(1.0);
        verify(securityAuditPort).record(
                eq(user.getId()),
                eq(SecurityAuditEventType.REFRESH_TOKEN_REUSE_DETECTED),
                eq("10.0.0.99"),
                any(String.class)
        );
    }

    @Test
    void refreshSession_throwsUnauthorized_whenTokenExpired() {
        User user = activeUser();
        Instant past = Instant.now().minusSeconds(120);
        RefreshToken expired = RefreshToken.issue(
                user.getId(), "hash-exp", UUID.randomUUID(), past, "127.0.0.1", "UA", past.minusSeconds(3600)
        );

        when(tokenService.hashRefreshToken("raw-exp")).thenReturn("hash-exp");
        when(refreshTokenRepository.findByTokenHash("hash-exp")).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> refreshSessionUseCase.execute("raw-exp", "127.0.0.1", "UA"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("expirado");
        assertThat(expired.getRevokedAt()).isNotNull();
        verify(refreshTokenRepository).save(expired);
    }

    @Test
    void refreshSession_throwsUnauthorized_whenCookieMissing() {
        assertThatThrownBy(() -> refreshSessionUseCase.execute(null, "127.0.0.1", "UA"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void logout_revokesFamilyAndAudits_whenValidRefreshCookieProvided() {
        UUID userId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        Instant now = Instant.now();
        RefreshToken token = RefreshToken.issue(
                userId, "hash-1", familyId, now.plusSeconds(3600), "127.0.0.1", "UA", now
        );

        when(tokenService.hashRefreshToken("raw-1")).thenReturn("hash-1");
        when(refreshTokenRepository.findByTokenHash("hash-1")).thenReturn(Optional.of(token));

        logoutUseCase.execute("raw-1", null, "127.0.0.1");

        verify(refreshTokenRepository).revokeFamily(eq(familyId), any(Instant.class));
        verify(securityAuditPort).record(eq(userId), eq(SecurityAuditEventType.LOGOUT), eq("127.0.0.1"), any(String.class));
    }

    @Test
    void logout_revokesAllUserTokens_whenOnlyBearerPrincipalProvided() {
        UUID userId = UUID.randomUUID();

        logoutUseCase.execute(null, userId, "127.0.0.1");

        verify(refreshTokenRepository).revokeAllByUserId(eq(userId), any(Instant.class));
        verify(securityAuditPort).record(eq(userId), eq(SecurityAuditEventType.LOGOUT), eq("127.0.0.1"), any(String.class));
    }
}
