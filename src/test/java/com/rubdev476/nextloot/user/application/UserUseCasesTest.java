package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.ImageCategory;
import com.rubdev476.nextloot.shared.domain.ImageStoragePort;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.BusinessProfile;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import com.rubdev476.nextloot.user.domain.UserType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserUseCasesTest {

    @Mock
    private UserRepositoryPort userRepository;

    @Mock
    private ImageStoragePort imageStoragePort;

    private GetUserProfileUseCase getUserProfileUseCase;
    private UpdateOwnProfileUseCase updateOwnProfileUseCase;
    private UpdateAvatarUseCase updateAvatarUseCase;
    private ProvisionOAuthUserUseCase provisionOAuthUserUseCase;

    @BeforeEach
    void setUp() {
        getUserProfileUseCase = new GetUserProfileUseCase(userRepository);
        updateOwnProfileUseCase = new UpdateOwnProfileUseCase(userRepository);
        updateAvatarUseCase = new UpdateAvatarUseCase(userRepository, imageStoragePort);
        provisionOAuthUserUseCase = new ProvisionOAuthUserUseCase(userRepository);
    }

    @Test
    void getPublicProfile_returnsViewWithActiveProductsCount_whenUserExistsAndEnabled() {
        User seller = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-1", "seller@nextloot.io", "Nexus Tech", "https://img/a.jpg"
        ));
        when(userRepository.findById(seller.getId())).thenReturn(Optional.of(seller));
        when(userRepository.countActiveProductsBySellerId(seller.getId())).thenReturn(3L);

        PublicUserProfileView view = getUserProfileUseCase.getPublicProfile(seller.getId());

        assertThat(view.id()).isEqualTo(seller.getId());
        assertThat(view.name()).isEqualTo("Nexus Tech");
        assertThat(view.activeProductsCount()).isEqualTo(3L);
    }

    @Test
    void getPublicProfile_throwsNotFound_whenUserMissing() {
        UUID missingId = UUID.randomUUID();
        when(userRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> getUserProfileUseCase.getPublicProfile(missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Usuario no encontrado");
    }

    @Test
    void updateOwnProfile_savesEmpresaWithBusinessProfile_whenValidCommandProvided() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-2", "alex@nextloot.io", "Alex", null
        ));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        BusinessProfile bp = new BusinessProfile(
                "Ensambles custom", "Zapopan, Jalisco", "Lun-Vie 10-19", "https://alexbuilder.mx"
        );

        OwnUserProfileView view = updateOwnProfileUseCase.execute(
                user.getId(),
                new UpdateOwnProfileCommand("Alex Builder Store", "+52 33 1234 5678", UserType.EMPRESA, bp)
        );

        assertThat(view.name()).isEqualTo("Alex Builder Store");
        assertThat(view.userType()).isEqualTo(UserType.EMPRESA);
        assertThat(view.businessProfile()).isNotNull();
        assertThat(view.businessProfile().address()).isEqualTo("Zapopan, Jalisco");
        assertThat(view.profileCompleted()).isTrue();
        assertThat(view.roles()).containsExactly(Role.ROLE_USER);
        verify(userRepository).save(user);
    }

    @Test
    void updateAvatar_uploadsImageAndSetsAvatarCustomized_whenUserExists() {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-3", "pixel@nextloot.io", "Pixel Gear", null
        ));
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        ImageUploadRequest uploadRequest = new ImageUploadRequest("avatar.png", "image/png", pngBytes, ImageCategory.AVATAR);

        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(imageStoragePort.uploadImage(any(ImageUploadRequest.class)))
                .thenReturn("https://images.unsplash.com/custom-avatar");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        OwnUserProfileView view = updateAvatarUseCase.execute(user.getId(), uploadRequest);

        assertThat(view.avatarUrl()).isEqualTo("https://images.unsplash.com/custom-avatar");
        assertThat(view.avatarCustomized()).isTrue();
        verify(imageStoragePort).uploadImage(uploadRequest.withAssetKey("user-" + user.getId()));
    }

    @Test
    void provisionOAuthUser_throwsConflict_whenEmailExistsUnderDifferentProvider() {
        User existingGoogleUser = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "google-999", "shared@nextloot.io", "Shared User", null
        ));
        OAuthUserProfile facebookAttempt = new OAuthUserProfile(
                AuthProvider.FACEBOOK, "fb-111", "shared@nextloot.io", "Shared User", null
        );

        when(userRepository.findByOAuthProviderAndProviderId(AuthProvider.FACEBOOK, "fb-111"))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmail("shared@nextloot.io"))
                .thenReturn(Optional.of(existingGoogleUser));

        assertThatThrownBy(() -> provisionOAuthUserUseCase.execute(facebookAttempt))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("otro proveedor");
    }
}
