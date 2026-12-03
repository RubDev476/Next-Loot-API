package com.rubdev476.nextloot.auth.infrastructure.jwt;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.PlainHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.rubdev476.nextloot.auth.domain.AuthenticatedPrincipal;
import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.User;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenAdapterTest {

    private static final String VALID_SECRET = "nextloot-test-secret-with-at-least-32-bytes-entropy-2026";
    private static final String DIFFERENT_SECRET = "another-secret-with-at-least-32-bytes-of-entropy-99999";

    private User sampleUser() {
        return User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE,
                "google-sub-123",
                "gamer@nextloot.io",
                "Alex Gamer",
                null
        ));
    }

    @Test
    void constructor_throwsIllegalState_whenSecretShorterThan32Bytes() {
        assertThatThrownBy(() -> new JwtTokenAdapter("too-short-secret", "nextloot-api", 15, 7))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void generateAndParseAccessToken_returnsPrincipal_whenTokenValid() {
        JwtTokenAdapter adapter = new JwtTokenAdapter(VALID_SECRET, "nextloot-api", 15, 7);
        User user = sampleUser();

        String jwt = adapter.generateAccessToken(user);
        Optional<AuthenticatedPrincipal> parsed = adapter.parseAndValidateAccessToken(jwt);

        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(user.getId());
        assertThat(parsed.get().email()).isEqualTo("gamer@nextloot.io");
        assertThat(parsed.get().roles()).containsExactly(Role.ROLE_USER);
    }

    @Test
    void parseAndValidateAccessToken_returnsEmpty_whenSignedWithDifferentSecret() {
        JwtTokenAdapter issuerAdapter = new JwtTokenAdapter(DIFFERENT_SECRET, "nextloot-api", 15, 7);
        JwtTokenAdapter verifierAdapter = new JwtTokenAdapter(VALID_SECRET, "nextloot-api", 15, 7);

        String forgedJwt = issuerAdapter.generateAccessToken(sampleUser());

        assertThat(verifierAdapter.parseAndValidateAccessToken(forgedJwt)).isEmpty();
    }

    @Test
    void parseAndValidateAccessToken_returnsEmpty_whenTokenExpired() throws Exception {
        JwtTokenAdapter adapter = new JwtTokenAdapter(VALID_SECRET, "nextloot-api", 15, 7);
        Instant past = Instant.now().minusSeconds(60);

        JWTClaimsSet expiredClaims = new JWTClaimsSet.Builder()
                .subject(UUID.randomUUID().toString())
                .issuer("nextloot-api")
                .issueTime(Date.from(past.minusSeconds(60)))
                .expirationTime(Date.from(past))
                .claim("email", "expired@nextloot.io")
                .claim("roles", List.of("ROLE_USER"))
                .build();

        SignedJWT expiredJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), expiredClaims);
        expiredJwt.sign(new MACSigner(VALID_SECRET.getBytes(StandardCharsets.UTF_8)));

        assertThat(adapter.parseAndValidateAccessToken(expiredJwt.serialize())).isEmpty();
    }

    @Test
    void parseAndValidateAccessToken_returnsEmpty_whenAlgNoneDowngradeAttempted() {
        JwtTokenAdapter adapter = new JwtTokenAdapter(VALID_SECRET, "nextloot-api", 15, 7);
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(UUID.randomUUID().toString())
                .issuer("nextloot-api")
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .claim("email", "attacker@nextloot.io")
                .claim("roles", List.of("ROLE_ADMIN"))
                .build();

        PlainJWT unsignedJwt = new PlainJWT(new PlainHeader(), claims);

        assertThat(adapter.parseAndValidateAccessToken(unsignedJwt.serialize())).isEmpty();
    }

    @Test
    void parseAndValidateAccessToken_returnsEmpty_whenIssuerMismatch() {
        JwtTokenAdapter wrongIssuer = new JwtTokenAdapter(VALID_SECRET, "other-issuer", 15, 7);
        JwtTokenAdapter verifier = new JwtTokenAdapter(VALID_SECRET, "nextloot-api", 15, 7);

        String token = wrongIssuer.generateAccessToken(sampleUser());

        assertThat(verifier.parseAndValidateAccessToken(token)).isEmpty();
    }

    @Test
    void opaqueRefreshTokenAndSha256Hash_produceUniqueTokensAndDeterministic64CharHex() {
        JwtTokenAdapter adapter = new JwtTokenAdapter(VALID_SECRET, "nextloot-api", 15, 7);

        String tokenA = adapter.generateOpaqueRefreshToken();
        String tokenB = adapter.generateOpaqueRefreshToken();
        String hashA1 = adapter.hashRefreshToken(tokenA);
        String hashA2 = adapter.hashRefreshToken(tokenA);

        assertThat(tokenA).isNotEqualTo(tokenB);
        assertThat(tokenA.length()).isGreaterThanOrEqualTo(43);
        assertThat(hashA1).hasSize(64).isEqualTo(hashA2).matches("^[0-9a-f]{64}$");
    }
}
