package com.rubdev476.nextloot.shared.infrastructure.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository backing {@link IdempotencyAdapter}.
 */
public interface SpringDataIdempotencyKeyRepository extends JpaRepository<IdempotencyKeyJpaEntity, String> {
}
