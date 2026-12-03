package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Immutable read-model DTO (Java {@code record}) representing the authenticated user's own
 * session and onboarding state returned by {@code GET/PATCH /api/v1/users/me} and
 * {@code PUT /api/v1/users/me/avatar}.
 *
 * @param id               user public UUID.
 * @param oauthProvider    external OAuth provider linked to the account.
 * @param name             display name.
 * @param email            account email address.
 * @param phone            optional contact phone number.
 * @param avatarUrl        current profile avatar HTTPS URL.
 * @param avatarCustomized {@code true} if the user uploaded a custom avatar.
 * @param userType         {@code PARTICULAR} or {@code EMPRESA}.
 * @param businessProfile  storefront details when {@code userType == EMPRESA} ({@code null} for {@code PARTICULAR}).
 * @param verified         community verified badge flag.
 * @param profileCompleted {@code false} until the user finishes post-OAuth onboarding.
 * @param enabled          account active flag.
 * @param roles            sorted list of assigned roles.
 * @param createdAt        account creation timestamp.
 * @param updatedAt        last profile update timestamp.
 */
public record OwnUserProfileView(
        UUID id,
        AuthProvider oauthProvider,
        String name,
        String email,
        String phone,
        String avatarUrl,
        boolean avatarCustomized,
        UserType userType,
        BusinessProfileView businessProfile,
        boolean verified,
        boolean profileCompleted,
        boolean enabled,
        List<Role> roles,
        Instant createdAt,
        Instant updatedAt
) {

    /**
     * Static Factory Method projecting a domain {@link User} aggregate into an authenticated session view.
     *
     * @param user domain aggregate.
     * @return immutable {@link OwnUserProfileView}.
     */
    public static OwnUserProfileView from(User user) {
        List<Role> sortedRoles = user.getRoles().stream()
                .sorted()
                .toList();
        return new OwnUserProfileView(
                user.getId(),
                user.getOauthProvider(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getAvatarUrl(),
                user.isAvatarCustomized(),
                user.getUserType(),
                BusinessProfileView.from(user.getBusinessProfile()),
                user.isVerified(),
                user.isProfileCompleted(),
                user.isEnabled(),
                sortedRoles,
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
