package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.user.domain.BusinessProfile;

/**
 * Immutable read-model DTO (Java {@code record}) exposing public storefront details
 * for {@code EMPRESA} accounts inside user profile responses.
 *
 * @param description   store specialty and warranty details.
 * @param address       physical pickup or store address.
 * @param businessHours optional business hours label.
 * @param websiteUrl    optional official store website URL.
 */
public record BusinessProfileView(
        String description,
        String address,
        String businessHours,
        String websiteUrl
) {

    /**
     * Static Factory Method projecting a domain {@link BusinessProfile} Value Object into a view.
     *
     * @param profile domain Value Object (nullable for {@code PARTICULAR} accounts).
     * @return immutable {@link BusinessProfileView}, or {@code null} when {@code profile} is null.
     */
    public static BusinessProfileView from(BusinessProfile profile) {
        if (profile == null) {
            return null;
        }
        return new BusinessProfileView(
                profile.description(),
                profile.address(),
                profile.businessHours(),
                profile.websiteUrl()
        );
    }
}
