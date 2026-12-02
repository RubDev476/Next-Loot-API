package com.rubdev476.nextloot.user.domain;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserTest {

    @Test
    void registerFromOAuth_initializesLeastPrivilegeDefaults_whenNewUserSignsIn() {
        OAuthUserProfile profile = new OAuthUserProfile(
                AuthProvider.GOOGLE,
                "google-sub-123",
                "PlayerOne@Example.com",
                "Player One",
                "https://lh3.googleusercontent.com/avatar.jpg"
        );

        User user = User.registerFromOAuth(profile);

        assertThat(user.getId()).isNotNull();
        assertThat(user.getOauthProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(user.getEmail()).isEqualTo("playerone@example.com");
        assertThat(user.getUserType()).isEqualTo(UserType.PARTICULAR);
        assertThat(user.getRoles()).containsExactly(Role.ROLE_CLIENTE);
        assertThat(user.isProfileCompleted()).isFalse();
        assertThat(user.isVerified()).isFalse();
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.isAvatarCustomized()).isFalse();
    }

    @Test
    void updateOwnProfile_updatesFieldsAndMarksCompleted_whenValidDataProvided() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-1", "gamer@test.com", "Gamer", null
        ));

        user.updateOwnProfile(
                "Gamer Pro Store",
                "+52 55 1111 2222",
                UserType.EMPRESA,
                EnumSet.of(Role.ROLE_CLIENTE, Role.ROLE_PROVEEDOR)
        );

        assertThat(user.getName()).isEqualTo("Gamer Pro Store");
        assertThat(user.getPhone()).isEqualTo("+52 55 1111 2222");
        assertThat(user.getUserType()).isEqualTo(UserType.EMPRESA);
        assertThat(user.getRoles()).containsExactlyInAnyOrder(Role.ROLE_CLIENTE, Role.ROLE_PROVEEDOR);
        assertThat(user.isProfileCompleted()).isTrue();
        assertThat(user.isProvider()).isTrue();
    }

    @Test
    void updateOwnProfile_throwsForbidden_whenAttemptingAdminPrivilegeEscalation() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-2", "attacker@test.com", "Attacker", null
        ));

        assertThatThrownBy(() -> user.updateOwnProfile(
                "Attacker",
                null,
                UserType.PARTICULAR,
                Set.of(Role.ROLE_CLIENTE, Role.ROLE_ADMIN)
        ))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("permiso");
    }

    @Test
    void updateOwnProfile_preservesAdminRole_whenExistingAdminEditsOwnProfile() {
        Instant now = Instant.now();
        User admin = User.reconstitute(
                UUID.randomUUID(),
                AuthProvider.GOOGLE,
                "admin-sub",
                "Ops Admin",
                "admin@nextloot.io",
                null,
                null,
                false,
                UserType.EMPRESA,
                true,
                true,
                true,
                EnumSet.of(Role.ROLE_CLIENTE, Role.ROLE_ADMIN),
                now,
                now
        );

        admin.updateOwnProfile("Ops Admin Updated", "+52 55 0000 0000", null, Set.of(Role.ROLE_PROVEEDOR));

        assertThat(admin.getRoles()).containsExactlyInAnyOrder(Role.ROLE_PROVEEDOR, Role.ROLE_ADMIN);
    }

    @Test
    void updateOwnProfile_throwsBadRequest_whenRolesSetEmpty() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-3", "buyer@test.com", "Buyer", null
        ));

        assertThatThrownBy(() -> user.updateOwnProfile("Buyer", null, null, Set.of()))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void syncFromOAuthLogin_preservesCustomAvatar_whenAvatarCustomizedIsTrue() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-4", "modder@test.com", "Modder", "https://google.com/old.jpg"
        ));
        user.updateCustomAvatar("https://res.cloudinary.com/nextloot/custom.png");

        user.syncFromOAuthLogin(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-4", "modder@test.com", "Modder", "https://google.com/new.jpg"
        ));

        assertThat(user.isAvatarCustomized()).isTrue();
        assertThat(user.getAvatarUrl()).isEqualTo("https://res.cloudinary.com/nextloot/custom.png");
    }

    @Test
    void syncFromOAuthLogin_updatesAvatar_whenAvatarCustomizedIsFalse() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-5", "fresh@test.com", "Fresh", "https://google.com/v1.jpg"
        ));

        user.syncFromOAuthLogin(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-5", "fresh@test.com", "Fresh", "https://google.com/v2.jpg"
        ));

        assertThat(user.isAvatarCustomized()).isFalse();
        assertThat(user.getAvatarUrl()).isEqualTo("https://google.com/v2.jpg");
    }
}
