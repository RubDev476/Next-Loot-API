package com.rubdev476.nextloot.shared.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Shared utility extracting the client's IP address consistently across security filters
 * and auth controllers (DRY). Honors the first entry of {@code X-Forwarded-For} when
 * running behind a reverse proxy or load balancer, falling back to {@code remoteAddr}.
 */
public final class ClientIpResolver {

    private ClientIpResolver() {
    }

    /**
     * Resolves the client IP address from the incoming servlet request.
     *
     * @param request incoming HTTP servlet request.
     * @return resolved IP string (never blank when request is valid).
     */
    public static String resolve(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
