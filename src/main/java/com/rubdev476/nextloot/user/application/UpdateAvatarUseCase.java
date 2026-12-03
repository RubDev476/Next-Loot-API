package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.shared.domain.ImageStoragePort;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Application Use Case handling custom profile avatar uploads ({@code PUT /api/v1/users/me/avatar}).
 * Coordinates domain account verification, binary Magic Bytes validation + upload via
 * {@link ImageStoragePort}, and marking {@code avatarCustomized = true} on the {@link User} aggregate.
 */
@Service
public class UpdateAvatarUseCase {

    private static final Logger log = LoggerFactory.getLogger(UpdateAvatarUseCase.class);

    private final UserRepositoryPort userRepository;
    private final ImageStoragePort imageStoragePort;

    /**
     * Creates the use case with constructor-injected repository and image storage ports.
     *
     * @param userRepository   outbound user repository port.
     * @param imageStoragePort outbound image storage port (Cloudinary or Unsplash fallback).
     */
    public UpdateAvatarUseCase(UserRepositoryPort userRepository, ImageStoragePort imageStoragePort) {
        this.userRepository = userRepository;
        this.imageStoragePort = imageStoragePort;
    }

    /**
     * Validates the authenticated user, uploads the validated image through {@link ImageStoragePort},
     * and persists the new custom avatar URL.
     *
     * @param authenticatedUserId UUID of the authenticated user.
     * @param imageRequest        immutable binary image payload.
     * @return updated {@link OwnUserProfileView}.
     */
    @Transactional
    public OwnUserProfileView execute(UUID authenticatedUserId, ImageUploadRequest imageRequest) {
        User user = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        user.assertEnabled();

        // Bind deterministic asset key so Cloudinary overwrites the previous avatar in place.
        ImageUploadRequest keyedRequest = imageRequest.withAssetKey("user-" + user.getId());
        String uploadedUrl = imageStoragePort.uploadImage(keyedRequest);
        user.updateCustomAvatar(uploadedUrl);

        User saved = userRepository.save(user);
        log.info("Updated custom avatar for user={} (cloudStorageActive={})",
                saved.getId(), imageStoragePort.isCloudStorageActive());

        return OwnUserProfileView.from(saved);
    }
}
