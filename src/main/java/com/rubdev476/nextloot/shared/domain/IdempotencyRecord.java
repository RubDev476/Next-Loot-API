package com.rubdev476.nextloot.shared.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable Value Object (Java {@code record}) representing a cached Stripe-style
 * idempotency execution entry persisted for critical {@code POST} mutations.
 *
 * @param idempotencyKey client-supplied unique key (header {@code Idempotency-Key}).
 * @param userId         UUID of the authenticated actor who originally executed the request.
 * @param endpoint       HTTP method and route path (e.g. {@code POST /api/v1/products}).
 * @param requestHash    hex-encoded SHA-256 hash of the normalized request payload.
 * @param responseStatus HTTP status code returned by the original execution.
 * @param responseBody   serialized JSON response body cached in PostgreSQL {@code JSONB}.
 * @param expiresAt      UTC timestamp after which this idempotency record expires.
 * @param createdAt      UTC creation timestamp.
 */
public record IdempotencyRecord(
        String idempotencyKey,
        UUID userId,
        String endpoint,
        String requestHash,
        int responseStatus,
        String responseBody,
        Instant expiresAt,
        Instant createdAt
) {

    /**
     * Checks whether this record is still within its validity window.
     *
     * @param now current UTC instant.
     * @return {@code true} if not yet expired.
     */
    public boolean isValidAt(Instant now) {
        return expiresAt.isAfter(now);
    }

    /**
     * Verifies whether an incoming retry matches the exact actor, endpoint, and payload hash
     * of the original request.
     *
     * @param actorId             UUID of the retrying actor.
     * @param targetEndpoint      endpoint path being invoked.
     * @param incomingRequestHash SHA-256 hash of the incoming request payload.
     * @return {@code true} if safe to replay the cached response.
     */
    public boolean matches(UUID actorId, String targetEndpoint, String incomingRequestHash) {
        return userId.equals(actorId)
                && endpoint.equals(targetEndpoint)
                && requestHash.equals(incomingRequestHash);
    }
}
