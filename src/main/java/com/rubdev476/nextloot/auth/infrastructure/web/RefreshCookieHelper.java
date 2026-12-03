package com.rubdev476.nextloot.auth.infrastructure.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Helper component encapsulating creation, extraction, and deletion of the {@code HttpOnly}
 * Refresh Token cookie.
 * Scopes the cookie path strictly to {@code /api/v1/auth} so the browser never sends the
 * refresh secret on ordinary catalog or product API calls (OWASP API2 / defense in depth),
 * and enforces {@code Secure=true} + {@code SameSite=Lax} in production.
 */
@Component
public class RefreshCookieHelper {

    /** Cookie path restricted exclusively to auth refresh/logout routes. */
    private static final String COOKIE_PATH = "/api/v1/auth";

    private final String cookieName;
    private final boolean secureCookie;
    private final String sameSite;

    /**
     * Initializes cookie attributes from environment-aware Spring properties.
     *
     * @param cookieName   cookie name (default {@code nextloot_refresh_token}).
     * @param secureCookie {@code true} in production (HTTPS-only), {@code false} in local HTTP dev.
     * @param sameSite     SameSite policy (default {@code Lax}).
     */
    public RefreshCookieHelper(
            @Value("${nextloot.security.cookie.name:nextloot_refresh_token}") String cookieName,
            @Value("${nextloot.security.cookie.secure:false}") boolean secureCookie,
            @Value("${nextloot.security.cookie.same-site:Lax}") String sameSite
    ) {
        this.cookieName = cookieName;
        this.secureCookie = secureCookie;
        this.sameSite = sameSite;
    }

    /**
     * Builds a {@code Set-Cookie} header carrying the newly issued opaque Refresh Token.
     *
     * @param rawRefreshToken raw opaque refresh token secret.
     * @param maxAgeSeconds   cookie lifetime in seconds.
     * @return formatted {@link ResponseCookie}.
     */
    public ResponseCookie buildRefreshCookie(String rawRefreshToken, long maxAgeSeconds) {
        return ResponseCookie.from(cookieName, rawRefreshToken)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite(sameSite)
                .path(COOKIE_PATH)
                .maxAge(Duration.ofSeconds(maxAgeSeconds))
                .build();
    }

    /**
     * Builds an expiring {@code Set-Cookie} header ({@code Max-Age=0}) to remove the cookie from the browser.
     *
     * @return clearing {@link ResponseCookie}.
     */
    public ResponseCookie buildClearCookie() {
        return ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite(sameSite)
                .path(COOKIE_PATH)
                .maxAge(Duration.ZERO)
                .build();
    }

    /**
     * Extracts the raw refresh token value from the incoming request cookies, if present.
     *
     * @param request incoming HTTP servlet request.
     * @return raw refresh token string if found and non-blank.
     */
    public Optional<String> extractRefreshToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return Optional.of(cookie.getValue().trim());
            }
        }
        return Optional.empty();
    }
}
