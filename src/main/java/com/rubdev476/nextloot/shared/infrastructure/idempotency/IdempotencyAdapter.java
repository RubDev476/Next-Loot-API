package com.rubdev476.nextloot.shared.infrastructure.idempotency;

import com.rubdev476.nextloot.shared.domain.IdempotencyPort;
import com.rubdev476.nextloot.shared.domain.IdempotencyRecord;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Persistence Adapter (Hexagonal Architecture — Adapter pattern) implementing
 * {@link IdempotencyPort} over PostgreSQL's {@code idempotency_keys} table.
 */
@Repository
public class IdempotencyAdapter implements IdempotencyPort {

    private final SpringDataIdempotencyKeyRepository repository;

    /**
     * Creates the adapter with constructor-injected Spring Data repository.
     *
     * @param repository Spring Data repository for idempotency keys.
     */
    public IdempotencyAdapter(SpringDataIdempotencyKeyRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<IdempotencyRecord> findByKey(String idempotencyKey) {
        return repository.findById(idempotencyKey).map(this::toDomain);
    }

    @Override
    public void save(IdempotencyRecord record) {
        IdempotencyKeyJpaEntity entity = new IdempotencyKeyJpaEntity();
        entity.setIdempotencyKey(record.idempotencyKey());
        entity.setUserId(record.userId());
        entity.setEndpoint(record.endpoint());
        entity.setRequestHash(record.requestHash());
        entity.setResponseStatus(record.responseStatus());
        entity.setResponseBody(record.responseBody());
        entity.setExpiresAt(record.expiresAt());
        entity.setCreatedAt(record.createdAt());
        repository.save(entity);
    }

    private IdempotencyRecord toDomain(IdempotencyKeyJpaEntity entity) {
        return new IdempotencyRecord(
                entity.getIdempotencyKey(),
                entity.getUserId(),
                entity.getEndpoint(),
                entity.getRequestHash(),
                entity.getResponseStatus(),
                entity.getResponseBody(),
                entity.getExpiresAt(),
                entity.getCreatedAt()
        );
    }
}
