package com.rubdev476.nextloot.auth.domain;

import com.rubdev476.nextloot.user.domain.User;

import java.util.Optional;

/**
 * Outbound Port (Hexagonal Architecture) abstracting cryptographic JWT signing/validation
 * and high-entropy opaque Refresh Token generation/hashing from domain and application layers.
 */
public interface TokenServicePort {

    /**
     * Generates a signed short-lived JWT Access Token carrying {@code sub}, {@code email}, and {@code roles}.
     *
     * @param user authenticated user aggregate.
     * @return compact serialized JWT string.
     */
    String generateAccessToken(User user);

    /**
     * Verifies cryptographic signature, issuer, and expiration of a raw Bearer JWT.
     *
     * @param token compact serialized JWT string.
     * @return verified {@link AuthenticatedPrincipal}, or empty if invalid/expired/tampered.
     */
    Optional<AuthenticatedPrincipal> parseAndValidateAccessToken(String token);

    /**
     * Generates a cryptographically strong 256-bit random URL-safe opaque Refresh Token.
     *
     * @return raw opaque refresh token secret (sent only in an {@code HttpOnly} cookie).
     */
    String generateOpaqueRefreshToken();

    /**
     * Computes the deterministic 64-character lowercase SHA-256 hex digest of a raw refresh token
     * so plaintext refresh tokens are never stored in PostgreSQL.
     *
     * @param rawRefreshToken raw opaque refresh token string.
     * @return 64-character SHA-256 hex hash.
     */
    String hashRefreshToken(String rawRefreshToken);

    /**
     * Returns configured Access Token lifetime in seconds.
     *
     * @return access token TTL in seconds.
     */
    long getAccessTokenTtlSeconds();

    /**
     * Returns configured Refresh Token lifetime in seconds.
     *
     * @return refresh token TTL in seconds.
     */
    long getRefreshTokenTtlSeconds();
}
