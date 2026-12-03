package com.rubdev476.nextloot.shared.domain;

/**
 * Canonical security audit event types persisted in {@code security_audit_logs}
 * for OWASP traceability and incident response.
 */
public enum SecurityAuditEventType {

    /** Successful session issuance (OAuth 2.0 or dev-login). */
    LOGIN_SUCCESS,

    /** Failed authentication attempt (for example OAuth 2.0 callback error or provider collision). */
    LOGIN_FAILED,

    /** Refresh token successfully rotated into a new token within the same session family. */
    REFRESH_ROTATED,

    /** Stolen or replayed refresh token detected; entire token family revoked (OWASP API2). */
    REFRESH_TOKEN_REUSE_DETECTED,

    /** Explicit session logout revoking the active token family. */
    LOGOUT,

    /** Authenticated user attempted to mutate a resource owned by another user (OWASP API1 BOLA). */
    OWNERSHIP_VIOLATION
}
