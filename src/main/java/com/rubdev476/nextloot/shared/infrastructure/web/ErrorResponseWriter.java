package com.rubdev476.nextloot.shared.infrastructure.web;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Utility component responsible for serializing standardized {@link ApiResponse} error
 * payloads directly to {@link HttpServletResponse}.
 * Needed by Servlet and Spring Security filters (such as JWT authentication and Bucket4j
 * rate limiting) that execute before Spring MVC and therefore bypass {@link GlobalExceptionHandler}.
 */
@Component
public class ErrorResponseWriter {

    /** Jackson 3 ObjectMapper managed by Spring Boot 4 for JSON serialization. */
    private final ObjectMapper objectMapper;

    /**
     * Creates the writer with constructor-injected Jackson 3 {@link ObjectMapper}.
     *
     * @param objectMapper Spring-configured Jackson 3 serializer.
     */
    public ErrorResponseWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Writes an {@link ApiResponse} error body to the HTTP response using UTF-8 JSON encoding.
     *
     * @param response servlet HTTP response to populate.
     * @param message  Spanish client-facing error message.
     * @param path     request URI that triggered the error.
     * @param status   HTTP status code to return (e.g. 401, 403, 429).
     * @throws IOException if writing to the response output stream fails.
     */
    public void write(
            HttpServletResponse response,
            String message,
            String path,
            int status
    ) throws IOException {
        ApiResponse<Object> payload = ApiResponse.error(message, path, status);

        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(payload));
    }
}
