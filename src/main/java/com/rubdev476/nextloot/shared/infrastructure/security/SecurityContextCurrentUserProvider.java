package com.rubdev476.nextloot.shared.infrastructure.security;

import com.rubdev476.nextloot.auth.domain.AuthenticatedPrincipal;
import com.rubdev476.nextloot.shared.domain.CurrentUserProvider;
import com.rubdev476.nextloot.shared.domain.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Production Security Adapter (Hexagonal Architecture — Adapter pattern) implementing
 * {@link CurrentUserProvider}. Resolves the acting user's UUID exclusively from the
 * cryptographically verified JWT {@link AuthenticatedPrincipal} stored in Spring Security's
 * {@link SecurityContextHolder} — never from URL parameters, headers, or JSON request bodies
 * (OWASP API1 BOLA/IDOR protection).
 */
@Component
public class SecurityContextCurrentUserProvider implements CurrentUserProvider {

    /**
     * Extracts the authenticated user's UUID from the active Spring Security context.
     *
     * @return verified user UUID from the JWT {@code sub} claim.
     * @throws UnauthorizedException if the current request is unauthenticated.
     */
    @Override
    public UUID getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedPrincipal principal) {
            return principal.userId();
        }
        throw new UnauthorizedException("Debes iniciar sesión para realizar esta operación");
    }
}
