package com.rubdev476.nextloot.shared.infrastructure.web;

import org.springframework.http.HttpStatus;

import java.util.Collections;

/**
 * Immutable generic response envelope (Java {@code record}) implementing the Static Factory
 * Method pattern to standardize every REST JSON response across NextLoot API, both for
 * successful operations and errors.
 * All client-facing {@code message} values must be provided in Spanish.
 *
 * @param <T>     payload type returned inside {@code data}.
 * @param error   {@code true} when the request failed, {@code false} when it succeeded.
 * @param message human-readable description of the operation outcome in Spanish.
 * @param path    request URI that produced this response.
 * @param status  numeric HTTP status code (e.g. 200, 201, 400, 401, 403, 404, 409, 429, 500).
 * @param data    response payload (DTO, paginated result, validation error map, or empty list).
 */
public record ApiResponse<T>(
        boolean error,
        String message,
        String path,
        int status,
        T data
) {

    /**
     * Static factory creating a standard HTTP 200 OK response.
     *
     * @param message Spanish success message.
     * @param path    requested URI.
     * @param data    response payload.
     * @param <T>     payload type.
     * @return standardized {@link ApiResponse} with {@code error = false} and {@code status = 200}.
     */
    public static <T> ApiResponse<T> ok(String message, String path, T data) {
        return new ApiResponse<>(false, message, path, HttpStatus.OK.value(), data);
    }

    /**
     * Static factory creating a standard HTTP 201 Created response.
     *
     * @param message Spanish creation success message.
     * @param path    requested URI.
     * @param data    newly created resource payload.
     * @param <T>     payload type.
     * @return standardized {@link ApiResponse} with {@code error = false} and {@code status = 201}.
     */
    public static <T> ApiResponse<T> created(String message, String path, T data) {
        return new ApiResponse<>(false, message, path, HttpStatus.CREATED.value(), data);
    }

    /**
     * Static factory creating a successful response with a custom HTTP status code.
     *
     * @param message Spanish success message.
     * @param path    requested URI.
     * @param status  HTTP status code.
     * @param data    response payload.
     * @param <T>     payload type.
     * @return standardized {@link ApiResponse} with {@code error = false}.
     */
    public static <T> ApiResponse<T> success(String message, String path, int status, T data) {
        return new ApiResponse<>(false, message, path, status, data);
    }

    /**
     * Static factory creating an error response without additional structured detail
     * (populates {@code data} with an empty list for consistent JSON shape).
     *
     * @param message Spanish error message safe for client display.
     * @param path    requested URI where the error occurred.
     * @param status  numeric HTTP error status code.
     * @return standardized {@link ApiResponse} with {@code error = true} and {@code data = []}.
     */
    public static ApiResponse<Object> error(String message, String path, int status) {
        return new ApiResponse<>(true, message, path, status, Collections.emptyList());
    }

    /**
     * Static factory creating an error response with structured details (e.g. per-field validation errors).
     *
     * @param message Spanish error message safe for client display.
     * @param path    requested URI where the error occurred.
     * @param status  numeric HTTP error status code.
     * @param data    structured error payload.
     * @param <T>     error detail payload type.
     * @return standardized {@link ApiResponse} with {@code error = true}.
     */
    public static <T> ApiResponse<T> error(String message, String path, int status, T data) {
        return new ApiResponse<>(true, message, path, status, data);
    }
}
