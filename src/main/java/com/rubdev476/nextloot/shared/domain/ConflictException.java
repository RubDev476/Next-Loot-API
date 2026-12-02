package com.rubdev476.nextloot.shared.domain;

/**
 * Domain exception thrown when a state conflict prevents completing an operation,
 * such as purchasing an already sold item, optimistic locking collisions, or reusing
 * an Idempotency-Key with a different payload. Mapped to HTTP 409 Conflict.
 */
public class ConflictException extends DomainException {

    /**
     * Creates a conflict exception with a user-facing message.
     *
     * @param message localized message describing the conflict.
     */
    public ConflictException(String message) {
        super(message);
    }
}
