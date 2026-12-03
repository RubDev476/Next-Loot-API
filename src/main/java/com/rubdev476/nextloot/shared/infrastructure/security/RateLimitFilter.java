package com.rubdev476.nextloot.shared.infrastructure.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.rubdev476.nextloot.shared.infrastructure.web.ClientIpResolver;
import com.rubdev476.nextloot.shared.infrastructure.web.ErrorResponseWriter;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * Servlet filter implementing route-differentiated Token Bucket Rate Limiting
 * (OWASP API4 — Unrestricted Resource Consumption protection) backed by Bucket4j
 * and bounded Caffeine caches (max 10,000 IPs, 15-minute idle expiration) to prevent
 * unbounded memory growth without requiring an external Redis cluster.
 * <ul>
 *   <li>Auth tier ({@code /api/v1/auth/**}): stricter burst and refill limits against brute-force/token abuse.</li>
 *   <li>General API tier ({@code /api/v1/**}): standard burst and refill limits for catalog and CRUD traffic.</li>
 * </ul>
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_CACHED_IPS = 10_000;
    private static final Duration CACHE_EXPIRE_AFTER_ACCESS = Duration.ofMinutes(15);

    private final Cache<String, Bucket> apiBuckets;
    private final Cache<String, Bucket> authBuckets;
    private final ErrorResponseWriter errorResponseWriter;

    private final long apiCapacity;
    private final long apiRefillTokens;
    private final long apiRefillMinutes;

    private final long authCapacity;
    private final long authRefillTokens;
    private final long authRefillMinutes;

    /**
     * Initializes both rate-limiting tiers from application properties.
     *
     * @param errorResponseWriter standardized JSON error writer for HTTP 429 responses.
     * @param apiCapacity         burst capacity for general {@code /api/v1/**} routes.
     * @param apiRefillTokens     tokens refilled per interval for general API routes.
     * @param apiRefillMinutes    refill interval in minutes for general API routes.
     * @param authCapacity        stricter burst capacity for {@code /api/v1/auth/**} routes.
     * @param authRefillTokens    stricter tokens refilled per interval for auth routes.
     * @param authRefillMinutes   refill interval in minutes for auth routes.
     */
    public RateLimitFilter(
            ErrorResponseWriter errorResponseWriter,
            @Value("${nextloot.security.rate-limit.api.capacity:60}") long apiCapacity,
            @Value("${nextloot.security.rate-limit.api.refill-tokens:30}") long apiRefillTokens,
            @Value("${nextloot.security.rate-limit.api.refill-minutes:1}") long apiRefillMinutes,
            @Value("${nextloot.security.rate-limit.auth.capacity:15}") long authCapacity,
            @Value("${nextloot.security.rate-limit.auth.refill-tokens:5}") long authRefillTokens,
            @Value("${nextloot.security.rate-limit.auth.refill-minutes:1}") long authRefillMinutes
    ) {
        this.errorResponseWriter = errorResponseWriter;
        this.apiCapacity = apiCapacity;
        this.apiRefillTokens = apiRefillTokens;
        this.apiRefillMinutes = apiRefillMinutes;
        this.authCapacity = authCapacity;
        this.authRefillTokens = authRefillTokens;
        this.authRefillMinutes = authRefillMinutes;

        this.apiBuckets = Caffeine.newBuilder()
                .maximumSize(MAX_CACHED_IPS)
                .expireAfterAccess(CACHE_EXPIRE_AFTER_ACCESS)
                .build();
        this.authBuckets = Caffeine.newBuilder()
                .maximumSize(MAX_CACHED_IPS)
                .expireAfterAccess(CACHE_EXPIRE_AFTER_ACCESS)
                .build();
    }

    /**
     * Skips rate limiting for non-API infrastructure routes (Actuator health probes, Swagger UI assets)
     * and CORS preflight {@code OPTIONS} requests.
     *
     * @param request incoming HTTP request.
     * @return {@code true} if the request should bypass rate limiting.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        if (path == null) {
            return true;
        }
        return !path.startsWith("/api/")
                && !path.startsWith("/oauth2/")
                && !path.startsWith("/login/oauth2/");
    }

    /**
     * Evaluates the client's IP token bucket for the matched route tier and writes HTTP 429
     * with a Spanish {@code ApiResponse} when exhausted.
     *
     * @param request     incoming HTTP servlet request.
     * @param response    outgoing HTTP servlet response.
     * @param filterChain remaining filter chain.
     * @throws ServletException if downstream filter execution fails.
     * @throws IOException      if writing the 429 response fails.
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();
        String clientIp = ClientIpResolver.resolve(request);
        boolean isAuthRoute = path.startsWith("/api/v1/auth/")
                || path.startsWith("/oauth2/")
                || path.startsWith("/login/oauth2/");

        Bucket bucket = isAuthRoute
                ? authBuckets.get(clientIp, key -> buildBucket(authCapacity, authRefillTokens, authRefillMinutes))
                : apiBuckets.get(clientIp, key -> buildBucket(apiCapacity, apiRefillTokens, apiRefillMinutes));

        if (bucket != null && bucket.tryConsume(1)) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setHeader("Retry-After", "60");
        errorResponseWriter.write(
                response,
                "Has excedido el límite de peticiones permitidas. Intenta nuevamente en unos instantes",
                path,
                HttpStatus.TOO_MANY_REQUESTS.value()
        );
    }

    private Bucket buildBucket(long capacity, long refillTokens, long refillMinutes) {
        return Bucket.builder()
                .addLimit(limit -> limit
                        .capacity(capacity)
                        .refillGreedy(refillTokens, Duration.ofMinutes(refillMinutes)))
                .build();
    }
}
