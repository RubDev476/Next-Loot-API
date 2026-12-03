package com.rubdev476.nextloot.shared.domain;

import java.util.UUID;

/**
 * Outbound Port (Hexagonal Architecture) for recording security-critical audit events
 * into persistent storage ({@code security_audit_logs}).
 * Implementations must persist entries in an independent transaction ({@code REQUIRES_NEW})
 * so audit records survive rollbacks triggered by {@code 401}/{@code 403} security exceptions.
 */
public interface SecurityAuditPort {

    /**
     * Records a security audit event.
     *
     * @param userId    actor UUID if known (nullable for anonymous/unauthenticated events).
     * @param eventType canonical security event category.
     * @param ipAddress client IP address if available (nullable).
     * @param details   sanitized diagnostic summary (max 500 chars; never contains raw tokens or secrets).
     */
    void record(UUID userId, SecurityAuditEventType eventType, String ipAddress, String details);
}
