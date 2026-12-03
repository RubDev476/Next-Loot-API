package com.rubdev476.nextloot.auth.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Rich Domain Entity representing a persisted rotating Refresh Token (pure Java, zero
 * Spring or JPA dependencies — Hexagonal Architecture + Tactical DDD).
 * Stores strictly the 64-character SHA-256 hash of the opaque token (never the raw secret)
 * and tracks {@code familyId} + {@code replacedByHash} to enable instant Reuse Detection
 * against stolen-token replay attacks (OWASP API2).
 */
public class RefreshToken {

    private static final int MAX_IP_LENGTH = 45;
    private static final int MAX_USER_AGENT_LENGTH = 255;

    private final UUID id;
    private final UUID userId;
    private final String tokenHash;
    private final UUID familyId;
    private final Instant expiresAt;
    private final String ipAddress;
    private final String userAgent;
    private final Instant createdAt;

    private Instant revokedAt;
    private String replacedByHash;

    private RefreshToken(
            UUID id,
            UUID userId,
            String tokenHash,
            UUID familyId,
            Instant expiresAt,
            Instant revokedAt,
            String replacedByHash,
            String ipAddress,
            String userAgent,
            Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash must not be null");
        this.familyId = Objects.requireNonNull(familyId, "familyId must not be null");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        this.revokedAt = revokedAt;
        this.replacedByHash = replacedByHash;
        this.ipAddress = truncate(ipAddress, MAX_IP_LENGTH);
        this.userAgent = truncate(userAgent, MAX_USER_AGENT_LENGTH);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    /**
     * Static Factory Method issuing a new active Refresh Token belonging to a session family.
     *
     * @param userId    authenticated user UUID.
     * @param tokenHash SHA-256 hex digest of the raw opaque refresh token.
     * @param familyId  session family UUID (new on login, preserved across rotations).
     * @param expiresAt UTC expiration timestamp.
     * @param ipAddress originating client IP address (nullable).
     * @param userAgent originating client User-Agent header (nullable).
     * @param now       current UTC instant.
     * @return new active {@link RefreshToken}.
     */
    public static RefreshToken issue(
            UUID userId,
            String tokenHash,
            UUID familyId,
            Instant expiresAt,
            String ipAddress,
            String userAgent,
            Instant now
    ) {
        return new RefreshToken(
                UUID.randomUUID(),
                userId,
                tokenHash,
                familyId,
                expiresAt,
                null,
                null,
                ipAddress,
                userAgent,
                now
        );
    }

    /**
     * Static Factory Method reconstituting a persisted {@link RefreshToken}.
     *
     * @param id             token row UUID.
     * @param userId         owner user UUID.
     * @param tokenHash      SHA-256 hash.
     * @param familyId       session family UUID.
     * @param expiresAt      expiration timestamp.
     * @param revokedAt      revocation timestamp (nullable).
     * @param replacedByHash hash of the replacement token after rotation (nullable).
     * @param ipAddress      client IP address.
     * @param userAgent      client User-Agent string.
     * @param createdAt      creation timestamp.
     * @return reconstituted {@link RefreshToken}.
     */
    public static RefreshToken reconstitute(
            UUID id,
            UUID userId,
            String tokenHash,
            UUID familyId,
            Instant expiresAt,
            Instant revokedAt,
            String replacedByHash,
            String ipAddress,
            String userAgent,
            Instant createdAt
    ) {
        return new RefreshToken(
                id, userId, tokenHash, familyId, expiresAt,
                revokedAt, replacedByHash, ipAddress, userAgent, createdAt
        );
    }

    /**
     * Indicates whether presenting this token constitutes a Reuse Attack (the token was
     * already rotated or explicitly revoked earlier).
     *
     * @return {@code true} if token reuse is detected.
     */
    public boolean isReuseDetected() {
        return this.revokedAt != null || this.replacedByHash != null;
    }

    /**
     * Checks whether the token has expired relative to {@code now}.
     *
     * @param now current UTC instant.
     * @return {@code true} if expired.
     */
    public boolean isExpiredAt(Instant now) {
        return !this.expiresAt.isAfter(now);
    }

    /**
     * Marks this token as rotated into a newly issued successor token within the same family.
     *
     * @param nextTokenHash SHA-256 hash of the newly issued replacement refresh token.
     * @param now           rotation timestamp.
     */
    public void rotate(String nextTokenHash, Instant now) {
        this.revokedAt = Objects.requireNonNull(now, "now must not be null");
        this.replacedByHash = Objects.requireNonNull(nextTokenHash, "nextTokenHash must not be null");
    }

    /**
     * Revokes this individual token (for example, on expiration or logout).
     *
     * @param now revocation timestamp.
     */
    public void revoke(Instant now) {
        if (this.revokedAt == null) {
            this.revokedAt = Objects.requireNonNull(now, "now must not be null");
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public UUID getFamilyId() {
        return familyId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public String getReplacedByHash() {
        return replacedByHash;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
