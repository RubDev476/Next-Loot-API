package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Application Use Case executing self-service profile updates and post-OAuth onboarding
 * ({@code PATCH /api/v1/users/me}). Delegates all business invariants and OWASP API3
 * anti-escalation guards to the rich {@link User} domain aggregate.
 */
@Service
public class UpdateOwnProfileUseCase {

    private static final Logger log = LoggerFactory.getLogger(UpdateOwnProfileUseCase.class);

    private final UserRepositoryPort userRepository;

    /**
     * Creates the use case with constructor-injected persistence port.
     *
     * @param userRepository outbound user repository port.
     */
    public UpdateOwnProfileUseCase(UserRepositoryPort userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Applies profile/onboarding updates to the authenticated user's aggregate and persists it.
     *
     * @param authenticatedUserId UUID of the authenticated user (never taken from request body).
     * @param command             validated self-service profile changes.
     * @return updated {@link OwnUserProfileView}.
     */
    @Transactional
    public OwnUserProfileView execute(UUID authenticatedUserId, UpdateOwnProfileCommand command) {
        User user = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        user.updateOwnProfile(
                command.name(),
                command.phone(),
                command.userType(),
                command.businessProfile()
        );

        User saved = userRepository.save(user);
        log.info("Updated own profile for user={} (userType={}, hasBusinessProfile={}, profileCompleted={})",
                saved.getId(), saved.getUserType(), saved.getBusinessProfile() != null, saved.isProfileCompleted());

        return OwnUserProfileView.from(saved);
    }
}
