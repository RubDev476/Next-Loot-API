package com.rubdev476.nextloot.auth.infrastructure.persistence;

import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Persistence Adapter (Hexagonal Architecture — Adapter pattern) implementing
 * {@link SecurityAuditPort} over PostgreSQL's {@code security_audit_logs} table.
 * Runs in {@link Propagation#REQUIRES_NEW} so security alerts (such as {@code OWNERSHIP_VIOLATION}
 * and {@code REFRESH_TOKEN_REUSE_DETECTED}) are always durably persisted even when the calling
 * business transaction rolls back due to {@code 401}/{@code 403} exceptions.
 */
@Repository
public class SecurityAuditPersistenceAdapter implements SecurityAuditPort {

    private static final int MAX_IP_LENGTH = 45;
    private static final int MAX_DETAILS_LENGTH = 500;

    private final SpringDataSecurityAuditLogRepository jpaRepository;

    /**
     * Creates the audit adapter with constructor-injected Spring Data repository.
     *
     * @param jpaRepository Spring Data repository for {@code security_audit_logs}.
     */
    public SecurityAuditPersistenceAdapter(SpringDataSecurityAuditLogRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UUID userId, SecurityAuditEventType eventType, String ipAddress, String details) {
        SecurityAuditLogJpaEntity entity = new SecurityAuditLogJpaEntity();
        entity.setId(UUID.randomUUID());
        entity.setUserId(userId);
        entity.setEventType(eventType.name());
        entity.setIpAddress(truncate(ipAddress, MAX_IP_LENGTH));
        entity.setDetails(truncate(details, MAX_DETAILS_LENGTH));
        entity.setCreatedAt(Instant.now());
        jpaRepository.save(entity);
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }
}
