package com.rubdev476.nextloot.shared.domain;

/**
 * Domain exception thrown when input violates a business validation rule
 * (for example, invalid price ranges, invalid image Magic Bytes, or malformed domain values).
 * Mapped to HTTP 400 Bad Request by the web infrastructure layer.
 */
public class BadRequestException extends DomainException {

    /**
     * Creates a bad-request domain exception with a user-facing message.
     *
     * @param message localized message describing the invalid input.
     */
    public BadRequestException(String message) {
        super(message);
    }
}
