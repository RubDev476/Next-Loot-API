package com.rubdev476.nextloot.auth.domain;

import com.rubdev476.nextloot.user.domain.Role;

import java.util.Set;
import java.util.UUID;

/**
 * Immutable Value Object (Java {@code record}) representing the verified identity extracted
 * from a valid Access Token JWT. Stored in Spring Security's {@code Authentication} principal
 * so downstream layers can resolve {@code userId} strictly from cryptographically verified claims
 * (OWASP API1 / API2).
 *
 * @param userId user public UUID ({@code sub} claim).
 * @param email  user email address ({@code email} claim).
 * @param roles  immutable set of verified roles ({@code roles} claim).
 */
public record AuthenticatedPrincipal(
        UUID userId,
        String email,
        Set<Role> roles
) {

    /**
     * Compact constructor ensuring immutable role snapshot.
     */
    public AuthenticatedPrincipal {
        roles = roles == null ? Set.of() : Set.copyOf(roles);
    }
}
