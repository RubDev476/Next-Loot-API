package com.rubdev476.nextloot.auth.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Spring Data JPA repository backing {@link SecurityAuditPersistenceAdapter}.
 */
public interface SpringDataSecurityAuditLogRepository extends JpaRepository<SecurityAuditLogJpaEntity, UUID> {
}
