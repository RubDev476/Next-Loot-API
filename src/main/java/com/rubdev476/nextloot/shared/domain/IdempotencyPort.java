package com.rubdev476.nextloot.shared.domain;

import java.util.Optional;

/**
 * Outbound Port (Hexagonal Architecture) abstracting persistence of {@code Idempotency-Key}
 * records used to guarantee exactly-once processing on critical {@code POST} endpoints.
 */
public interface IdempotencyPort {

    /**
     * Looks up a previously stored idempotency record by its key.
     *
     * @param idempotencyKey client-supplied idempotency key.
     * @return matching {@link IdempotencyRecord}, if present.
     */
    Optional<IdempotencyRecord> findByKey(String idempotencyKey);

    /**
     * Persists or replaces an idempotency record (for instance, replacing an expired key).
     *
     * @param record immutable idempotency entry to store.
     */
    void save(IdempotencyRecord record);
}
