package com.rubdev476.nextloot.auth.domain;

import com.rubdev476.nextloot.user.domain.User;

/**
 * Immutable Value Object (Java {@code record}) returned by session issuance and rotation use cases.
 * Separates the short-lived Bearer Access Token (delivered in JSON) from the raw opaque Refresh
 * Token (delivered strictly inside an {@code HttpOnly} cookie and never serialized in JSON).
 *
 * @param accessToken                 signed JWT Access Token (15 minutes TTL).
 * @param accessTokenExpiresInSeconds Access Token lifetime in seconds.
 * @param rawRefreshToken             unhashed opaque Refresh Token to set in the {@code HttpOnly} cookie.
 * @param refreshTokenMaxAgeSeconds   Refresh Token cookie max-age in seconds (7 days).
 * @param user                        authenticated user aggregate snapshot.
 */
public record IssuedSession(
        String accessToken,
        long accessTokenExpiresInSeconds,
        String rawRefreshToken,
        long refreshTokenMaxAgeSeconds,
        User user
) {
}
