package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Application Use Case retrieving public seller profiles and authenticated user session profiles.
 * Operates exclusively through {@link UserRepositoryPort} (Hexagonal Architecture).
 */
@Service
public class GetUserProfileUseCase {

    private final UserRepositoryPort userRepository;

    /**
     * Creates the use case with constructor-injected persistence port.
     *
     * @param userRepository outbound user repository port.
     */
    public GetUserProfileUseCase(UserRepositoryPort userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Loads a seller's public profile along with their active product count.
     * Disabled accounts are treated as not found to avoid leaking account state publicly.
     *
     * @param userId public UUID of the requested user.
     * @return public seller profile view.
     * @throws ResourceNotFoundException if the user does not exist or is disabled.
     */
    @Transactional(readOnly = true)
    public PublicUserProfileView getPublicProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .filter(User::isEnabled)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        long activeProductsCount = userRepository.countActiveProductsBySellerId(user.getId());
        return PublicUserProfileView.from(user, activeProductsCount);
    }

    /**
     * Loads the full private profile and onboarding state for the currently authenticated user.
     *
     * @param authenticatedUserId UUID of the authenticated actor.
     * @return authenticated user's profile view.
     * @throws ResourceNotFoundException if the user record cannot be found.
     */
    @Transactional(readOnly = true)
    public OwnUserProfileView getOwnProfile(UUID authenticatedUserId) {
        User user = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        user.assertEnabled();
        return OwnUserProfileView.from(user);
    }
}
