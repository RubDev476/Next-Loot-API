package com.rubdev476.nextloot.shared.infrastructure.idempotency;

import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.IdempotencyPort;
import com.rubdev476.nextloot.shared.domain.IdempotencyRecord;
import com.rubdev476.nextloot.shared.infrastructure.web.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    private IdempotencyPort idempotencyPort;

    private ObjectMapper objectMapper;
    private IdempotencyService service;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        service = new IdempotencyService(idempotencyPort, objectMapper);
    }

    @Test
    void execute_replaysCachedResponseWithoutReexecuting_whenSameKeyAndPayload() {
        UUID userId = UUID.randomUUID();
        String endpoint = "POST /api/v1/products/1/purchase";
        String payload = "purchase:1:buyer:" + userId;
        ApiResponse<String> original = ApiResponse.ok("Producto comprado exitosamente", "/api/v1/products/1/purchase", "OK_DATA");
        String cachedJson = objectMapper.writeValueAsString(original);

        IdempotencyRecord cached = new IdempotencyRecord(
                "idem-key-001",
                userId,
                endpoint,
                IdempotencyService.sha256Hex(payload),
                200,
                cachedJson,
                Instant.now().plusSeconds(3600),
                Instant.now()
        );
        when(idempotencyPort.findByKey("idem-key-001")).thenReturn(Optional.of(cached));

        AtomicInteger executions = new AtomicInteger(0);
        ResponseEntity<ApiResponse<String>> response = service.execute(
                "idem-key-001",
                userId,
                endpoint,
                payload,
                String.class,
                () -> {
                    executions.incrementAndGet();
                    return ResponseEntity.ok(original);
                }
        );

        assertThat(executions.get()).isZero();
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().data()).isEqualTo("OK_DATA");
        verify(idempotencyPort, never()).save(any());
    }

    @Test
    void execute_throwsConflict_whenSameKeyReusedWithDifferentPayload() {
        UUID userId = UUID.randomUUID();
        String endpoint = "POST /api/v1/products";
        IdempotencyRecord cached = new IdempotencyRecord(
                "idem-key-002",
                userId,
                endpoint,
                IdempotencyService.sha256Hex("original-payload"),
                201,
                "{}",
                Instant.now().plusSeconds(3600),
                Instant.now()
        );
        when(idempotencyPort.findByKey("idem-key-002")).thenReturn(Optional.of(cached));

        assertThatThrownBy(() -> service.execute(
                "idem-key-002",
                userId,
                endpoint,
                "tampered-different-payload",
                String.class,
                () -> ResponseEntity.ok(ApiResponse.ok("ok", endpoint, "x"))
        ))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Idempotency-Key");
    }

    @Test
    void execute_runsActionAndPersistsRecord_whenKeyIsNew() {
        UUID userId = UUID.randomUUID();
        when(idempotencyPort.findByKey("idem-key-new")).thenReturn(Optional.empty());

        ResponseEntity<ApiResponse<String>> response = service.execute(
                "idem-key-new",
                userId,
                "POST /api/v1/products",
                "payload-1",
                String.class,
                () -> ResponseEntity.status(201).body(ApiResponse.created("Creado", "/api/v1/products", "prod-1"))
        );

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        verify(idempotencyPort).save(any(IdempotencyRecord.class));
    }

    @Test
    void execute_skipsPersistence_whenHeaderAbsent() {
        ResponseEntity<ApiResponse<String>> response = service.execute(
                null,
                UUID.randomUUID(),
                "POST /api/v1/products",
                "payload",
                String.class,
                () -> ResponseEntity.ok(ApiResponse.ok("ok", "/api/v1/products", "done"))
        );

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(idempotencyPort, never()).findByKey(any());
        verify(idempotencyPort, never()).save(any());
    }
}
