package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.user.domain.BusinessProfile;
import com.rubdev476.nextloot.user.domain.UserType;

/**
 * Immutable Command object (Java {@code record}, Command pattern) conveying
 * self-service profile and onboarding changes to {@link UpdateOwnProfileUseCase}.
 * Deliberately excludes {@code roles}, {@code verified}, {@code enabled}, {@code email},
 * and {@code oauthProvider} to prevent OWASP API3 Mass Assignment and privilege escalation.
 *
 * @param name            optional new display name.
 * @param phone           optional new contact phone number.
 * @param userType        optional new account type ({@code PARTICULAR} or {@code EMPRESA}).
 * @param businessProfile optional storefront profile (required when account type is {@code EMPRESA},
 *                        forbidden when {@code PARTICULAR}).
 */
public record UpdateOwnProfileCommand(
        String name,
        String phone,
        UserType userType,
        BusinessProfile businessProfile
) {
}
