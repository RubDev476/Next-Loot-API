package com.rubdev476.nextloot.shared.domain;

/**
 * Domain exception thrown when an authenticated actor attempts an operation they are
 * not authorized to perform (for example, modifying a product owned by another seller,
 * protecting against OWASP API1 BOLA/IDOR). Mapped to HTTP 403 Forbidden.
 */
public class ForbiddenOperationException extends DomainException {

    /**
     * Creates a forbidden-operation exception with a user-facing message.
     *
     * @param message localized message explaining why the action was denied.
     */
    public ForbiddenOperationException(String message) {
        super(message);
    }
}
