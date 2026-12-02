package com.rubdev476.nextloot.shared.infrastructure.security;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.CurrentUserProvider;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

/**
 * Temporary development-only Adapter for {@link CurrentUserProvider} active exclusively
 * under {@code @Profile("dev")} prior to Step 4 (Spring Security + JWT).
 * Reads the optional {@code X-Dev-User-Id} header so developers can test {@code /me} endpoints
 * and ownership checks live in Swagger UI, defaulting to the first seeded seller when omitted.
 * Will be replaced by a verified JWT {@code SecurityContext} adapter in Step 4.
 */
@Component
@Profile("dev")
public class DevCurrentUserProvider implements CurrentUserProvider {

    private static final Logger log = LoggerFactory.getLogger(DevCurrentUserProvider.class);

    /** Optional development header allowing Swagger callers to switch between seeded users. */
    public static final String DEV_USER_HEADER = "X-Dev-User-Id";

    /** Deterministic UUID of the first seeded seller (Nexus Tech Hardware) from V2__seed_users.sql. */
    public static final UUID DEFAULT_DEV_USER_ID =
            UUID.fromString("11111111-1111-4111-8111-111111111101");

    /**
     * Resolves the acting user UUID from {@code X-Dev-User-Id}, or falls back to
     * {@link #DEFAULT_DEV_USER_ID} if the header is absent.
     *
     * @return resolved development user UUID.
     * @throws BadRequestException if {@code X-Dev-User-Id} is present but not a valid UUID.
     */
    @Override
    public UUID getCurrentUserId() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return DEFAULT_DEV_USER_ID;
        }

        HttpServletRequest request = attributes.getRequest();
        String headerValue = request.getHeader(DEV_USER_HEADER);
        if (headerValue == null || headerValue.isBlank()) {
            return DEFAULT_DEV_USER_ID;
        }

        try {
            UUID resolved = UUID.fromString(headerValue.trim());
            log.debug("Resolved dev actor from {} header: {}", DEV_USER_HEADER, resolved);
            return resolved;
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("La cabecera 'X-Dev-User-Id' debe ser un UUID válido");
        }
    }
}
