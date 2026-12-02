package com.rubdev476.nextloot.shared.domain;

/**
 * Domain exception thrown when an uploaded payload exceeds the allowed business size limit
 * (e.g. images larger than 5 MB — OWASP API4 resource consumption protection).
 * Mapped to HTTP 413 Content Too Large by the web infrastructure layer.
 */
public class PayloadTooLargeException extends DomainException {

    /**
     * Creates a payload-too-large exception with a user-facing Spanish message.
     *
     * @param message localized message describing the exceeded size limit.
     */
    public PayloadTooLargeException(String message) {
        super(message);
    }
}
