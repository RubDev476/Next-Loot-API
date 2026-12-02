package com.rubdev476.nextloot.shared.domain;

/**
 * Abstract base exception for all domain and business-rule violations in NextLoot.
 * Kept strictly in pure Java without framework dependencies so domain modules remain
 * independent of HTTP or persistence concerns (Hexagonal Architecture).
 */
public abstract class DomainException extends RuntimeException {

    /**
     * Creates a new domain exception with a client-facing message.
     *
     * @param message descriptive explanation of the business rule violation (Spanish for client responses).
     */
    protected DomainException(String message) {
        super(message);
    }

    /**
     * Creates a new domain exception wrapping an underlying cause.
     *
     * @param message descriptive explanation of the error.
     * @param cause   original cause for internal server logging.
     */
    protected DomainException(String message, Throwable cause) {
        super(message, cause);
    }
}
