package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Immutable read-model DTO (Java {@code record}) exposing public seller profile information
 * for {@code GET /api/v1/users/{id}}. Includes {@code businessProfile} for {@code EMPRESA}
 * storefronts and omits internal security metadata (OWASP API3).
 *
 * @param id                  user public UUID.
 * @param name                public display name.
 * @param email               public contact email displayed on seller cards.
 * @param phone               optional contact phone number.
 * @param avatarUrl           profile picture HTTPS URL.
 * @param userType            {@code PARTICULAR} or {@code EMPRESA}.
 * @param businessProfile     storefront details for {@code EMPRESA} accounts ({@code null} for {@code PARTICULAR}).
 * @param verified            community verified badge flag.
 * @param roles               sorted list of assigned roles.
 * @param activeProductsCount count of active, available listings published by this seller.
 * @param createdAt           account registration timestamp.
 */
public record PublicUserProfileView(
        UUID id,
        String name,
        String email,
        String phone,
        String avatarUrl,
        UserType userType,
        BusinessProfileView businessProfile,
        boolean verified,
        List<Role> roles,
        long activeProductsCount,
        Instant createdAt
) {

    /**
     * Static Factory Method projecting a domain {@link User} and active product count into a public view.
     *
     * @param user                domain aggregate.
     * @param activeProductsCount number of active listings owned by the user.
     * @return immutable {@link PublicUserProfileView}.
     */
    public static PublicUserProfileView from(User user, long activeProductsCount) {
        List<Role> sortedRoles = user.getRoles().stream()
                .sorted()
                .toList();
        return new PublicUserProfileView(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getAvatarUrl(),
                user.getUserType(),
                BusinessProfileView.from(user.getBusinessProfile()),
                user.isVerified(),
                sortedRoles,
                activeProductsCount,
                user.getCreatedAt()
        );
    }
}
