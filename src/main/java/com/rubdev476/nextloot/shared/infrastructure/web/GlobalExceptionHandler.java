package com.rubdev476.nextloot.shared.infrastructure.web;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.PayloadTooLargeException;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.shared.domain.UnauthorizedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Centralized REST exception translator implementing the Advice/Interceptor pattern.
 * Converts pure domain exceptions and Spring MVC errors into consistent {@link ApiResponse}
 * JSON responses with Spanish client-facing messages while preventing stack traces or
 * internal infrastructure details from leaking to API consumers (OWASP API8).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Handles {@link ResourceNotFoundException} raised by domain or application services.
     *
     * @param ex      missing resource domain exception.
     * @param request current HTTP request.
     * @return HTTP 404 Not Found with a standardized {@link ApiResponse}.
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Object>> handleNotFound(
            ResourceNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    /**
     * Handles {@link UnauthorizedException} raised when authentication is missing, invalid,
     * expired, or revoked (including refresh-token reuse detection).
     *
     * @param ex      unauthorized domain exception.
     * @param request current HTTP request.
     * @return HTTP 401 Unauthorized with a standardized {@link ApiResponse}.
     */
    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Object>> handleUnauthorized(
            UnauthorizedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), request);
    }

    /**
     * Handles {@link ForbiddenOperationException} raised when ownership or business authorization fails.
     *
     * @param ex      forbidden operation domain exception.
     * @param request current HTTP request.
     * @return HTTP 403 Forbidden with a standardized {@link ApiResponse}.
     */
    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<ApiResponse<Object>> handleForbidden(
            ForbiddenOperationException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, ex.getMessage(), request);
    }

    /**
     * Handles {@link ConflictException} raised on state conflicts, concurrent purchases,
     * or idempotency payload mismatches.
     *
     * @param ex      conflict domain exception.
     * @param request current HTTP request.
     * @return HTTP 409 Conflict with a standardized {@link ApiResponse}.
     */
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiResponse<Object>> handleConflict(
            ConflictException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    /**
     * Handles JPA optimistic locking collisions ({@code @Version}) cleanly as HTTP 409 Conflict
     * so clients know to reload the latest state before retrying.
     *
     * @param ex      Spring/Hibernate optimistic locking exception.
     * @param request current HTTP request.
     * @return HTTP 409 Conflict with a sanitized Spanish message.
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Object>> handleOptimisticLock(
            ObjectOptimisticLockingFailureException ex,
            HttpServletRequest request
    ) {
        log.warn("Optimistic locking conflict at {}: {}", request.getRequestURI(), ex.getMessage());
        return build(
                HttpStatus.CONFLICT,
                "El recurso fue modificado por otra operación concurrente. Recarga e intenta de nuevo",
                request
        );
    }

    /**
     * Handles {@link BadRequestException} raised for domain input violations.
     *
     * @param ex      bad request domain exception.
     * @param request current HTTP request.
     * @return HTTP 400 Bad Request with the domain message.
     */
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiResponse<Object>> handleBadRequest(
            BadRequestException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    /**
     * Handles Bean Validation ({@code @Valid}) failures on request bodies by collecting
     * every invalid field and its validation message into an ordered map.
     *
     * @param ex      validation exception containing field errors.
     * @param request current HTTP request.
     * @return HTTP 400 Bad Request containing field-level validation details.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(err -> fieldErrors.putIfAbsent(err.getField(), err.getDefaultMessage()));

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error(
                        "Error de validación en los datos enviados",
                        request.getRequestURI(),
                        HttpStatus.BAD_REQUEST.value(),
                        fieldErrors
                ));
    }

    /**
     * Handles Bean Validation failures triggered on query/path parameters ({@code @Validated}).
     *
     * @param ex      constraint violation exception.
     * @param request current HTTP request.
     * @return HTTP 400 Bad Request containing parameter-level validation errors.
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request
    ) {
        Map<String, String> violations = new LinkedHashMap<>();
        ex.getConstraintViolations().forEach(violation ->
                violations.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage())
        );

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error(
                        "Error de validación en los parámetros de la petición",
                        request.getRequestURI(),
                        HttpStatus.BAD_REQUEST.value(),
                        violations
                ));
    }

    /**
     * Handles type conversion errors in path or query parameters (for example, an invalid UUID).
     *
     * @param ex      type mismatch exception.
     * @param request current HTTP request.
     * @return HTTP 400 Bad Request identifying the invalid parameter name.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Object>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request
    ) {
        String message = "El parámetro '" + ex.getName() + "' tiene un formato inválido";
        return build(HttpStatus.BAD_REQUEST, message, request);
    }

    /**
     * Handles missing required query parameters.
     *
     * @param ex      missing parameter exception.
     * @param request current HTTP request.
     * @return HTTP 400 Bad Request indicating which parameter is missing.
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingParameter(
            MissingServletRequestParameterException ex,
            HttpServletRequest request
    ) {
        String message = "Falta el parámetro obligatorio '" + ex.getParameterName() + "'";
        return build(HttpStatus.BAD_REQUEST, message, request);
    }

    /**
     * Handles malformed JSON payloads or unreadable request bodies without exposing parser internals.
     *
     * @param ex      message-not-readable exception.
     * @param request current HTTP request.
     * @return HTTP 400 Bad Request with a sanitized Spanish message.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> handleUnreadableBody(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        log.debug("Malformed request body at {}: {}", request.getRequestURI(), ex.getMessage());
        return build(
                HttpStatus.BAD_REQUEST,
                "El cuerpo de la petición JSON no es válido o contiene valores no permitidos",
                request
        );
    }

    /**
     * Handles missing multipart file parts in {@code multipart/form-data} endpoints.
     *
     * @param ex      missing part exception.
     * @param request current HTTP request.
     * @return HTTP 400 Bad Request identifying the missing multipart part.
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingPart(
            MissingServletRequestPartException ex,
            HttpServletRequest request
    ) {
        String message = "Falta la parte obligatoria '" + ex.getRequestPartName() + "' en la petición";
        return build(HttpStatus.BAD_REQUEST, message, request);
    }

    /**
     * Handles requests sent with an unsupported {@code Content-Type} header.
     *
     * @param ex      unsupported media type exception.
     * @param request current HTTP request.
     * @return HTTP 415 Unsupported Media Type with a Spanish message.
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Object>> handleUnsupportedMediaType(
            HttpMediaTypeNotSupportedException ex,
            HttpServletRequest request
    ) {
        return build(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Tipo de contenido no soportado para esta petición",
                request
        );
    }

    /**
     * Handles {@link PayloadTooLargeException} raised by domain/storage size validation (5 MB cap).
     *
     * @param ex      payload-too-large domain exception.
     * @param request current HTTP request.
     * @return HTTP 413 Content Too Large with the domain message.
     */
    @ExceptionHandler(PayloadTooLargeException.class)
    public ResponseEntity<ApiResponse<Object>> handlePayloadTooLarge(
            PayloadTooLargeException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONTENT_TOO_LARGE, ex.getMessage(), request);
    }

    /**
     * Handles multipart upload size violations exceeding the configured 5 MB limit (OWASP API4).
     *
     * @param ex      multipart upload size exception.
     * @param request current HTTP request.
     * @return HTTP 413 Content Too Large with a clear Spanish message.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Object>> handleMaxUploadSize(
            MaxUploadSizeExceededException ex,
            HttpServletRequest request
    ) {
        return build(
                HttpStatus.CONTENT_TOO_LARGE,
                "El archivo excede el tamaño máximo permitido de 5 MB",
                request
        );
    }

    /**
     * Handles requests to non-existent endpoints.
     *
     * @param ex      Spring MVC no-resource-found exception.
     * @param request current HTTP request.
     * @return HTTP 404 Not Found with a generic Spanish message.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Object>> handleNoResourceFound(
            NoResourceFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "Recurso no encontrado", request);
    }

    /**
     * Handles unsupported HTTP verbs on existing routes.
     *
     * @param ex      method-not-supported exception.
     * @param request current HTTP request.
     * @return HTTP 405 Method Not Allowed with a Spanish message.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Object>> handleMethodNotAllowed(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, "Método HTTP no permitido para esta ruta", request);
    }

    /**
     * Fallback safety net for any unhandled exception.
     * Logs the complete stack trace internally while returning a generic HTTP 500 message.
     *
     * @param ex      unexpected exception.
     * @param request current HTTP request.
     * @return HTTP 500 Internal Server Error without leaking sensitive server details.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleUnexpected(
            Exception ex,
            HttpServletRequest request
    ) {
        log.error("Unhandled exception at {}", request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servidor", request);
    }

    /**
     * Helper assembling a standardized error {@link ResponseEntity}.
     *
     * @param status  HTTP status code.
     * @param message Spanish error message.
     * @param request HTTP request providing the URI path.
     * @return assembled {@link ResponseEntity} wrapping {@link ApiResponse}.
     */
    private ResponseEntity<ApiResponse<Object>> build(
            HttpStatus status,
            String message,
            HttpServletRequest request
    ) {
        return ResponseEntity
                .status(status)
                .body(ApiResponse.error(message, request.getRequestURI(), status.value()));
    }
}
