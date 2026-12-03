package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserType;

import java.util.UUID;

/**
 * Immutable lightweight seller projection (Java {@code record}) embedded inside
 * {@link ProductView} responses. Exposes only public contact and verification fields
 * required by product cards and detail pages.
 *
 * @param id        seller public UUID.
 * @param name      seller display name.
 * @param email     seller public contact email.
 * @param phone     optional seller contact phone.
 * @param avatarUrl seller profile avatar HTTPS URL.
 * @param userType  {@code PARTICULAR} or {@code EMPRESA}.
 * @param verified  verified community badge flag.
 */
public record SellerSummaryView(
        UUID id,
        String name,
        String email,
        String phone,
        String avatarUrl,
        UserType userType,
        boolean verified
) {

    /**
     * Static Factory Method projecting a domain {@link User} into a {@link SellerSummaryView}.
     *
     * @param user seller domain aggregate.
     * @return immutable {@link SellerSummaryView}, or {@code null} if {@code user} is null.
     */
    public static SellerSummaryView from(User user) {
        if (user == null) {
            return null;
        }
        return new SellerSummaryView(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getAvatarUrl(),
                user.getUserType(),
                user.isVerified()
        );
    }
}
