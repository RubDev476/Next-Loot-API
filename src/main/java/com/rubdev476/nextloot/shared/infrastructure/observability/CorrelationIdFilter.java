package com.rubdev476.nextloot.shared.infrastructure.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Servlet filter implementing the Chain of Responsibility pattern at the highest precedence
 * to attach a Correlation ID ({@code X-Request-Id}) to every incoming HTTP request.
 * The ID is propagated into SLF4J's Mapped Diagnostic Context (MDC) so every log line
 * emitted during the request can be correlated end-to-end, and echoed back in the HTTP response.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    /** HTTP header name used to propagate the request correlation identifier. */
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    /** SLF4J MDC key referenced by the console logging pattern in application.yaml. */
    public static final String MDC_KEY = "requestId";

    /**
     * Strict whitelist for client-supplied correlation IDs (alphanumeric, hyphens, underscores,
     * max 64 chars) to prevent log forging / CRLF injection attacks (OWASP logging hardening).
     */
    private static final Pattern SAFE_REQUEST_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{1,64}$");

    /**
     * Resolves or generates a safe correlation ID, binds it to MDC for the duration of the
     * request, attaches it to the response header, and guarantees MDC cleanup in a finally block
     * to prevent thread-pool context leaks.
     *
     * @param request     incoming HTTP servlet request.
     * @param response    outgoing HTTP servlet response.
     * @param filterChain remaining filter chain.
     * @throws ServletException if downstream filter execution fails.
     * @throws IOException      if I/O fails while handling the request.
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String requestId = resolveOrGenerateRequestId(request.getHeader(REQUEST_ID_HEADER));
        MDC.put(MDC_KEY, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    /**
     * Accepts a caller-provided correlation ID only if it matches {@link #SAFE_REQUEST_ID_PATTERN};
     * otherwise generates a fresh random UUID.
     *
     * @param incomingHeader raw {@code X-Request-Id} header value (may be null or untrusted).
     * @return validated or newly generated correlation ID.
     */
    private String resolveOrGenerateRequestId(String incomingHeader) {
        if (incomingHeader != null) {
            String trimmed = incomingHeader.trim();
            if (SAFE_REQUEST_ID_PATTERN.matcher(trimmed).matches()) {
                return trimmed;
            }
        }
        return UUID.randomUUID().toString();
    }
}
