package com.rubdev476.nextloot.shared.domain;

/**
 * Domain exception thrown when a requested aggregate or resource cannot be found
 * (or has been soft-deleted). Mapped to HTTP 404 Not Found by the web infrastructure layer.
 */
public class ResourceNotFoundException extends DomainException {

    /**
     * Creates a resource-not-found exception with a user-facing message.
     *
     * @param message localized message describing the missing resource.
     */
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
