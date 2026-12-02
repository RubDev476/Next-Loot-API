package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.UserType;

import java.util.Set;

/**
 * Immutable Command object (Java {@code record}, CQRS/Command pattern) conveying
 * self-service profile and onboarding changes to {@link UpdateOwnProfileUseCase}.
 * Deliberately excludes privileged fields ({@code verified}, {@code enabled}, {@code email},
 * {@code oauthProvider}) to prevent OWASP API3 Mass Assignment.
 *
 * @param name     optional new display name.
 * @param phone    optional new contact phone number.
 * @param userType optional new account type ({@code PARTICULAR} or {@code EMPRESA}).
 * @param roles    optional set of requested self-assignable roles ({@code ROLE_CLIENTE}, {@code ROLE_PROVEEDOR}).
 */
public record UpdateOwnProfileCommand(
        String name,
        String phone,
        UserType userType,
        Set<Role> roles
) {
}
