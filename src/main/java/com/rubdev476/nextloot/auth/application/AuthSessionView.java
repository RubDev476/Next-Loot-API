package com.rubdev476.nextloot.auth.application;

import com.rubdev476.nextloot.auth.domain.IssuedSession;
import com.rubdev476.nextloot.user.application.OwnUserProfileView;

/**
 * Immutable REST response DTO (Java {@code record}) returned after login or session refresh.
 * Carries only the short-lived Bearer Access Token and current user session snapshot;
 * the rotating opaque Refresh Token travels strictly in an {@code HttpOnly} cookie.
 *
 * @param accessToken signed JWT Access Token (15 minutes TTL).
 * @param tokenType   token type constant ({@code "Bearer"}).
 * @param expiresIn   Access Token lifetime in seconds.
 * @param user        authenticated user's profile and onboarding state ({@code profileCompleted}).
 */
public record AuthSessionView(
        String accessToken,
        String tokenType,
        long expiresIn,
        OwnUserProfileView user
) {

    /**
     * Static Factory Method projecting an {@link IssuedSession} into a safe JSON DTO
     * (never exposing the raw refresh token in JSON).
     *
     * @param session issued session domain object.
     * @return immutable {@link AuthSessionView}.
     */
    public static AuthSessionView from(IssuedSession session) {
        return new AuthSessionView(
                session.accessToken(),
                "Bearer",
                session.accessTokenExpiresInSeconds(),
                OwnUserProfileView.from(session.user())
        );
    }
}
