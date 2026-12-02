package com.rubdev476.nextloot.user.application;

import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Application Use Case handling provider-agnostic OAuth 2.0 user provisioning (Google today,
 * Facebook in the future, and {@code dev-login} in Step 4).
 * Resolves existing users by {@code (oauthProvider, oauthProviderId)}, enforces email-conflict
 * protection across different providers (OWASP API2 anti-account-takeover), and respects the
 * hybrid avatar policy on returning logins.
 */
@Service
public class ProvisionOAuthUserUseCase {

    private static final Logger log = LoggerFactory.getLogger(ProvisionOAuthUserUseCase.class);

    private final UserRepositoryPort userRepository;

    /**
     * Creates the use case with constructor-injected persistence port.
     *
     * @param userRepository outbound user repository port.
     */
    public ProvisionOAuthUserUseCase(UserRepositoryPort userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Finds or registers a user from normalized OAuth 2.0 identity claims.
     *
     * @param profile normalized OAuth profile claims.
     * @return persisted {@link User} aggregate ready for session issuance.
     * @throws ConflictException if the email is already bound to a different OAuth provider.
     */
    @Transactional
    public User execute(OAuthUserProfile profile) {
        Optional<User> existingByProvider = userRepository.findByOAuthProviderAndProviderId(
                profile.provider(),
                profile.providerId()
        );

        if (existingByProvider.isPresent()) {
            User existing = existingByProvider.get();
            existing.syncFromOAuthLogin(profile);
            User updated = userRepository.save(existing);
            log.info("Authenticated returning OAuth user={} via {}", updated.getId(), profile.provider());
            return updated;
        }

        // Prevent cross-provider account takeover when an unlinked provider supplies an existing email.
        Optional<User> existingByEmail = userRepository.findByEmail(profile.email());
        if (existingByEmail.isPresent()) {
            log.warn("Blocked cross-provider OAuth login collision for provider={}", profile.provider());
            throw new ConflictException(
                    "Ya existe una cuenta registrada con este correo electrónico mediante otro proveedor de acceso"
            );
        }

        User newUser = User.registerFromOAuth(profile);
        User saved = userRepository.save(newUser);
        log.info("Registered new OAuth user={} via {} (profileCompleted=false)",
                saved.getId(), profile.provider());
        return saved;
    }
}
