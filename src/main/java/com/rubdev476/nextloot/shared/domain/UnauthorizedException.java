package com.rubdev476.nextloot.shared.domain;

/**
 * Domain exception thrown when authentication is missing, invalid, expired, or revoked
 * (e.g. invalid JWT, expired refresh token, or detected refresh-token reuse attack).
 * Mapped to HTTP 401 Unauthorized by the web infrastructure layer.
 */
public class UnauthorizedException extends DomainException {

    /**
     * Creates an unauthorized domain exception with a user-facing Spanish message.
     *
     * @param message localized message explaining the authentication failure.
     */
    public UnauthorizedException(String message) {
        super(message);
    }
}
