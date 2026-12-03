package com.rubdev476.nextloot.shared.infrastructure.idempotency;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.IdempotencyPort;
import com.rubdev476.nextloot.shared.domain.IdempotencyRecord;
import com.rubdev476.nextloot.shared.infrastructure.web.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Reusable Stripe-style Idempotency coordinator implementing the Template/Interceptor pattern
 * for critical {@code POST} endpoints ({@code POST /api/v1/products} and
 * {@code POST /api/v1/products/{id}/purchase}).
 * <ul>
 *   <li>Same {@code Idempotency-Key} + same actor/endpoint/payload → replays the cached JSON response without re-executing.</li>
 *   <li>Same {@code Idempotency-Key} + different payload/endpoint/actor → fails fast with HTTP {@code 409 Conflict}.</li>
 * </ul>
 */
@Service
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);

    /** Standard HTTP header carrying the client-generated idempotency key. */
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    /** Maximum key length matching the PostgreSQL {@code VARCHAR(100)} primary key. */
    private static final int MAX_KEY_LENGTH = 100;

    /** Retention window for cached idempotency responses (24 hours). */
    private static final Duration KEY_TTL = Duration.ofHours(24);

    private final IdempotencyPort idempotencyPort;
    private final ObjectMapper objectMapper;

    /**
     * Creates the idempotency coordinator with constructor-injected storage port and Jackson 3 mapper.
     *
     * @param idempotencyPort outbound idempotency persistence port.
     * @param objectMapper    Spring-configured Jackson 3 {@link ObjectMapper}.
     */
    public IdempotencyService(IdempotencyPort idempotencyPort, ObjectMapper objectMapper) {
        this.idempotencyPort = idempotencyPort;
        this.objectMapper = objectMapper;
    }

    /**
     * Executes an action with optional Stripe-style idempotency protection inside a single transaction.
     * If {@code rawKey} is null or blank, the action runs normally without caching.
     *
     * @param rawKey         optional {@code Idempotency-Key} header value.
     * @param actorId        UUID of the authenticated actor.
     * @param endpoint       logical endpoint identifier (e.g. {@code POST /api/v1/products}).
     * @param requestPayload deterministic canonical string representing the request payload.
     * @param dataType       expected {@code ApiResponse<T>} payload class for typed deserialization.
     * @param action         business execution supplier invoked only on first execution.
     * @param <T>            response payload type.
     * @return fresh or replayed {@link ResponseEntity} wrapping {@link ApiResponse}.
     */
    @Transactional
    public <T> ResponseEntity<ApiResponse<T>> execute(
            String rawKey,
            UUID actorId,
            String endpoint,
            String requestPayload,
            Class<T> dataType,
            Supplier<ResponseEntity<ApiResponse<T>>> action
    ) {
        if (rawKey == null || rawKey.isBlank()) {
            return action.get();
        }

        String key = rawKey.trim();
        if (key.length() > MAX_KEY_LENGTH) {
            throw new BadRequestException("La cabecera 'Idempotency-Key' no puede exceder los 100 caracteres");
        }

        Instant now = Instant.now();
        String requestHash = sha256Hex(requestPayload);

        Optional<IdempotencyRecord> existingOpt = idempotencyPort.findByKey(key);
        if (existingOpt.isPresent()) {
            IdempotencyRecord existing = existingOpt.get();
            if (existing.isValidAt(now)) {
                if (!existing.matches(actorId, endpoint, requestHash)) {
                    log.warn("Idempotency-Key conflict for key='{}' at endpoint='{}' by user={}",
                            key, endpoint, actorId);
                    throw new ConflictException(
                            "La cabecera Idempotency-Key ya fue utilizada con una petición diferente"
                    );
                }
                log.info("Replaying cached idempotent response for key='{}' at endpoint='{}'", key, endpoint);
                return replayResponse(existing, dataType);
            }
        }

        ResponseEntity<ApiResponse<T>> result = action.get();
        ApiResponse<T> body = result.getBody();
        if (body != null) {
            String serializedBody = objectMapper.writeValueAsString(body);
            IdempotencyRecord record = new IdempotencyRecord(
                    key,
                    actorId,
                    endpoint,
                    requestHash,
                    result.getStatusCode().value(),
                    serializedBody,
                    now.plus(KEY_TTL),
                    now
            );
            try {
                idempotencyPort.save(record);
            } catch (DataIntegrityViolationException ex) {
                throw new ConflictException(
                        "Ya existe una petición concurrente en curso con la misma cabecera Idempotency-Key"
                );
            }
        }

        return result;
    }

    /**
     * Deserializes a cached {@link IdempotencyRecord} back into a typed {@link ResponseEntity}.
     *
     * @param record   cached idempotency record.
     * @param dataType expected generic payload type inside {@link ApiResponse}.
     * @param <T>      payload type.
     * @return reconstructed {@link ResponseEntity}.
     */
    private <T> ResponseEntity<ApiResponse<T>> replayResponse(IdempotencyRecord record, Class<T> dataType) {
        JavaType responseType = objectMapper.getTypeFactory()
                .constructParametricType(ApiResponse.class, dataType);
        ApiResponse<T> cachedBody = objectMapper.readValue(record.responseBody(), responseType);
        return ResponseEntity.status(record.responseStatus()).body(cachedBody);
    }

    /**
     * Computes a deterministic lowercase SHA-256 hex digest of the canonical request payload.
     *
     * @param payload canonical string payload.
     * @return 64-character lowercase hexadecimal SHA-256 hash.
     */
    public static String sha256Hex(String payload) {
        return sha256Hex((payload == null ? "" : payload).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Computes a deterministic lowercase SHA-256 hex digest of raw binary bytes (lossless for files).
     *
     * @param bytes raw binary bytes.
     * @return 64-character lowercase hexadecimal SHA-256 hash.
     */
    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes == null ? new byte[0] : bytes);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
