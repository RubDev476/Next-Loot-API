package com.rubdev476.nextloot.shared.domain;

import java.util.UUID;

/**
 * Outbound Port (Hexagonal Architecture) resolving the unique identifier of the currently
 * authenticated actor.
 * Keeps application and web layers decoupled from the underlying authentication mechanism:
 * resolved via a development header adapter prior to Step 4, and exclusively from the verified
 * JWT {@code SecurityContext} once Spring Security is activated (OWASP API1 BOLA protection).
 */
public interface CurrentUserProvider {

    /**
     * Returns the UUID of the currently authenticated user for the active request.
     *
     * @return authenticated user UUID.
     */
    UUID getCurrentUserId();
}
