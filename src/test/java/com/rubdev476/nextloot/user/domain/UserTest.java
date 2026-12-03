package com.rubdev476.nextloot.user.domain;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserTest {

    private BusinessProfile validStoreProfile() {
        return new BusinessProfile(
                "Especialistas en GPUs y ensambles custom con garantía directa",
                "Av. Insurgentes Sur 1450, CDMX",
                "Lun-Sáb 10:00 a 20:00",
                "https://nexustech.io"
        );
    }

    @Test
    void registerFromOAuth_initializesRoleUserAndParticularDefaults_whenNewUserSignsIn() {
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
        assertThat(user.getBusinessProfile()).isNull();
        assertThat(user.getRoles()).containsExactly(Role.ROLE_USER);
        assertThat(user.isProfileCompleted()).isFalse();
        assertThat(user.isVerified()).isFalse();
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.isAvatarCustomized()).isFalse();
    }

    @Test
    void updateOwnProfile_transitionsToEmpresaWithBusinessProfile_whenValidDataProvided() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-1", "store@test.com", "Gamer Store", null
        ));

        user.updateOwnProfile("Gamer Pro Store", "+52 55 1111 2222", UserType.EMPRESA, validStoreProfile());

        assertThat(user.getName()).isEqualTo("Gamer Pro Store");
        assertThat(user.getPhone()).isEqualTo("+52 55 1111 2222");
        assertThat(user.getUserType()).isEqualTo(UserType.EMPRESA);
        assertThat(user.getBusinessProfile()).isNotNull();
        assertThat(user.getBusinessProfile().websiteUrl()).isEqualTo("https://nexustech.io");
        assertThat(user.isProfileCompleted()).isTrue();
    }

    @Test
    void updateOwnProfile_throwsBadRequest_whenSwitchingToEmpresaWithoutBusinessProfile() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-2", "store2@test.com", "Store", null
        ));

        assertThatThrownBy(() -> user.updateOwnProfile("Store", null, UserType.EMPRESA, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("EMPRESA");
    }

    @Test
    void updateOwnProfile_throwsBadRequest_whenParticularSubmitsBusinessProfile() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-3", "buyer@test.com", "Buyer", null
        ));

        assertThatThrownBy(() -> user.updateOwnProfile("Buyer", null, UserType.PARTICULAR, validStoreProfile()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("EMPRESA");
    }

    @Test
    void updateOwnProfile_clearsBusinessProfile_whenSwitchingFromEmpresaToParticular() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-4", "switch@test.com", "Shop", null
        ));
        user.updateOwnProfile("Shop", null, UserType.EMPRESA, validStoreProfile());
        assertThat(user.getBusinessProfile()).isNotNull();

        user.updateOwnProfile("Personal Account", null, UserType.PARTICULAR, null);

        assertThat(user.getUserType()).isEqualTo(UserType.PARTICULAR);
        assertThat(user.getBusinessProfile()).isNull();
    }

    @Test
    void businessProfile_rejectsUnsafeJavascriptUrlScheme() {
        assertThatThrownBy(() -> new BusinessProfile(
                "Store desc",
                "Main St 123",
                null,
                "javascript:alert(1)"
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("http://");
    }

    @Test
    void syncFromOAuthLogin_preservesCustomAvatar_whenAvatarCustomizedIsTrue() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-5", "modder@test.com", "Modder", "https://google.com/old.jpg"
        ));
        user.updateCustomAvatar("https://res.cloudinary.com/nextloot/custom.png");

        user.syncFromOAuthLogin(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-5", "modder@test.com", "Modder", "https://google.com/new.jpg"
        ));

        assertThat(user.isAvatarCustomized()).isTrue();
        assertThat(user.getAvatarUrl()).isEqualTo("https://res.cloudinary.com/nextloot/custom.png");
    }

    @Test
    void syncFromOAuthLogin_updatesAvatar_whenAvatarCustomizedIsFalse() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-6", "fresh@test.com", "Fresh", "https://google.com/v1.jpg"
        ));

        user.syncFromOAuthLogin(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-6", "fresh@test.com", "Fresh", "https://google.com/v2.jpg"
        ));

        assertThat(user.isAvatarCustomized()).isFalse();
        assertThat(user.getAvatarUrl()).isEqualTo("https://google.com/v2.jpg");
    }
}
