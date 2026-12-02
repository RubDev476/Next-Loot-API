package com.rubdev476.nextloot.shared.infrastructure.web;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleNotFound_returns404ApiResponse_whenResourceNotFoundExceptionThrown() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products/123");

        ResponseEntity<ApiResponse<Object>> response = handler.handleNotFound(
                new ResourceNotFoundException("Producto no encontrado"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().error()).isTrue();
        assertThat(response.getBody().status()).isEqualTo(404);
        assertThat(response.getBody().message()).isEqualTo("Producto no encontrado");
        assertThat(response.getBody().path()).isEqualTo("/api/v1/products/123");
    }

    @Test
    void handleForbidden_returns403ApiResponse_whenForbiddenOperationExceptionThrown() {
        MockHttpServletRequest request = new MockHttpServletRequest("DELETE", "/api/v1/products/123");

        ResponseEntity<ApiResponse<Object>> response = handler.handleForbidden(
                new ForbiddenOperationException("No tienes permiso para modificar este producto"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(403);
        assertThat(response.getBody().error()).isTrue();
    }

    @Test
    void handleConflict_returns409ApiResponse_whenConflictExceptionThrown() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/products/123/purchase");

        ResponseEntity<ApiResponse<Object>> response = handler.handleConflict(
                new ConflictException("El producto ya fue vendido"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(409);
    }

    @Test
    void handleOptimisticLock_returns409ApiResponse_whenConcurrentUpdateOccurs() {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/v1/products/123");

        ResponseEntity<ApiResponse<Object>> response = handler.handleOptimisticLock(
                new ObjectOptimisticLockingFailureException("ProductJpaEntity", "123"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(409);
        assertThat(response.getBody().message()).contains("concurrente");
    }

    @Test
    void handleBadRequest_returns400ApiResponse_whenBadRequestExceptionThrown() {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/v1/users/me/avatar");

        ResponseEntity<ApiResponse<Object>> response = handler.handleBadRequest(
                new BadRequestException("Formato de imagen inválido"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(400);
    }

    @Test
    void handleUnexpected_returnsSanitized500ApiResponse_whenUnhandledExceptionThrown() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products");

        ResponseEntity<ApiResponse<Object>> response = handler.handleUnexpected(
                new RuntimeException("Sensitive DB credential leaked"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(500);
        assertThat(response.getBody().message()).isEqualTo("Error interno del servidor");
        assertThat(response.getBody().message()).doesNotContain("Sensitive");
    }
}
