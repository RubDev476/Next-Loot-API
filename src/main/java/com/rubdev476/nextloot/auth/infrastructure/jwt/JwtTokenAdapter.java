package com.rubdev476.nextloot.auth.infrastructure.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.rubdev476.nextloot.auth.domain.AuthenticatedPrincipal;
import com.rubdev476.nextloot.auth.domain.TokenServicePort;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Cryptographic Adapter (Hexagonal Architecture — Adapter pattern) implementing
 * {@link TokenServicePort} with Nimbus JOSE+JWT ({@code HS256}) for short-lived Access Tokens,
 * 256-bit {@link SecureRandom} opaque Refresh Tokens, and SHA-256 hex digesting.
 * Enforces a fail-fast minimum 32-byte signing secret length at startup (OWASP API2).
 */
@Component
public class JwtTokenAdapter implements TokenServicePort {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenAdapter.class);
    private static final int MIN_SECRET_BYTES = 32;
    private static final int OPAQUE_REFRESH_TOKEN_BYTES = 32;

    private final byte[] secretBytes;
    private final String issuer;
    private final long accessTokenTtlSeconds;
    private final long refreshTokenTtlSeconds;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Initializes the JWT adapter and validates signing secret entropy at boot (fail-fast).
     *
     * @param secret                HMAC-SHA256 signing secret (must be at least 32 UTF-8 bytes).
     * @param issuer                expected {@code iss} claim value.
     * @param accessTokenTtlMinutes Access Token lifetime in minutes (default 15).
     * @param refreshTokenTtlDays   Refresh Token lifetime in days (default 7).
     */
    public JwtTokenAdapter(
            @Value("${nextloot.security.jwt.secret}") String secret,
            @Value("${nextloot.security.jwt.issuer:nextloot-api}") String issuer,
            @Value("${nextloot.security.jwt.access-token-ttl-minutes:15}") long accessTokenTtlMinutes,
            @Value("${nextloot.security.jwt.refresh-token-ttl-days:7}") long refreshTokenTtlDays
    ) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT signing secret (nextloot.security.jwt.secret) must be at least 32 bytes long for HS256"
            );
        }
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.issuer = issuer;
        this.accessTokenTtlSeconds = accessTokenTtlMinutes * 60L;
        this.refreshTokenTtlSeconds = refreshTokenTtlDays * 24L * 60L * 60L;
    }

    /**
     * Generates a compact HS256-signed JWT Access Token carrying {@code sub}, {@code email},
     * {@code roles}, {@code iss}, {@code iat}, {@code exp}, and unique {@code jti}.
     *
     * @param user authenticated user aggregate.
     * @return signed JWT compact string.
     */
    @Override
    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(accessTokenTtlSeconds);

        List<String> roleNames = user.getRoles().stream()
                .map(Role::name)
                .sorted()
                .toList();

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(user.getId().toString())
                .issuer(issuer)
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiresAt))
                .claim("email", user.getEmail())
                .claim("roles", roleNames)
                .build();

        try {
            SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            signedJWT.sign(new MACSigner(secretBytes));
            return signedJWT.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign JWT Access Token", ex);
        }
    }

    /**
     * Strictly verifies algorithm ({@code HS256} only — blocks {@code alg:none} downgrade attacks),
     * HMAC signature, issuer, expiration, and claims shape before returning an {@link AuthenticatedPrincipal}.
     *
     * @param token raw Bearer token string.
     * @return verified principal or empty when invalid/expired.
     */
    @Override
    public Optional<AuthenticatedPrincipal> parseAndValidateAccessToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            SignedJWT signedJWT = SignedJWT.parse(token.trim());
            if (!JWSAlgorithm.HS256.equals(signedJWT.getHeader().getAlgorithm())) {
                log.debug("Rejected JWT with unexpected algorithm: {}", signedJWT.getHeader().getAlgorithm());
                return Optional.empty();
            }
            if (!signedJWT.verify(new MACVerifier(secretBytes))) {
                log.debug("Rejected JWT with invalid HMAC signature");
                return Optional.empty();
            }

            JWTClaimsSet claims = signedJWT.getJWTClaimsSet();
            Date expiration = claims.getExpirationTime();
            if (expiration == null || !expiration.toInstant().isAfter(Instant.now())) {
                log.debug("Rejected expired JWT");
                return Optional.empty();
            }
            if (!issuer.equals(claims.getIssuer())) {
                log.debug("Rejected JWT with unexpected issuer: {}", claims.getIssuer());
                return Optional.empty();
            }

            UUID userId = UUID.fromString(claims.getSubject());
            String email = claims.getStringClaim("email");
            List<String> rawRoles = claims.getStringListClaim("roles");
            Set<Role> roles = (rawRoles == null ? List.<String>of() : rawRoles).stream()
                    .map(Role::valueOf)
                    .collect(Collectors.toSet());

            if (roles.isEmpty()) {
                return Optional.empty();
            }

            return Optional.of(new AuthenticatedPrincipal(userId, email, roles));
        } catch (ParseException | JOSEException | IllegalArgumentException ex) {
            log.debug("Failed to parse or validate JWT: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Generates a 256-bit cryptographically random URL-safe opaque refresh token.
     *
     * @return URL-safe Base64 string without padding.
     */
    @Override
    public String generateOpaqueRefreshToken() {
        byte[] randomBytes = new byte[OPAQUE_REFRESH_TOKEN_BYTES];
        secureRandom.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    /**
     * Computes a 64-character lowercase SHA-256 hex digest of the raw refresh token.
     *
     * @param rawRefreshToken raw opaque refresh token.
     * @return SHA-256 hex digest.
     */
    @Override
    public String hashRefreshToken(String rawRefreshToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawRefreshToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    @Override
    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }

    @Override
    public long getRefreshTokenTtlSeconds() {
        return refreshTokenTtlSeconds;
    }
}
