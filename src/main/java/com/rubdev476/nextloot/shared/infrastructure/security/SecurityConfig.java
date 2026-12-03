package com.rubdev476.nextloot.shared.infrastructure.security;

import com.rubdev476.nextloot.auth.infrastructure.jwt.JwtAuthenticationFilter;
import com.rubdev476.nextloot.auth.infrastructure.oauth2.HttpCookieOAuth2AuthorizationRequestRepository;
import com.rubdev476.nextloot.auth.infrastructure.oauth2.OAuth2AuthenticationFailureHandler;
import com.rubdev476.nextloot.auth.infrastructure.oauth2.OAuth2AuthenticationSuccessHandler;
import com.rubdev476.nextloot.shared.infrastructure.web.ErrorResponseWriter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Central Spring Security 7 configuration enforcing stateless JWT authentication, strict
 * CORS origin whitelisting, OWASP security headers, route-differentiated rate limiting,
 * and clean Spanish JSON responses for {@code 401}/{@code 403} security denials (OWASP API2, API5, API8).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitFilter rateLimitFilter;
    private final ErrorResponseWriter errorResponseWriter;
    private final ObjectProvider<ClientRegistrationRepository> clientRegistrationRepositoryProvider;
    private final ObjectProvider<HttpCookieOAuth2AuthorizationRequestRepository> oauth2AuthRequestRepoProvider;
    private final ObjectProvider<OAuth2AuthenticationSuccessHandler> oauth2SuccessHandlerProvider;
    private final ObjectProvider<OAuth2AuthenticationFailureHandler> oauth2FailureHandlerProvider;
    private final List<String> allowedOrigins;
    private final boolean metricsPublic;

    /**
     * Creates the security configuration with constructor-injected filters, optional OAuth 2.0
     * components (Strategy + Fallback), and environment properties.
     *
     * @param jwtAuthenticationFilter              stateless Bearer JWT authentication filter.
     * @param rateLimitFilter                      Bucket4j + Caffeine rate limiting filter.
     * @param errorResponseWriter                  JSON error serializer for 401/403 filter responses.
     * @param clientRegistrationRepositoryProvider optional OAuth 2.0 client repository (present only when configured).
     * @param oauth2AuthRequestRepoProvider        stateless signed-cookie OAuth 2.0 state repository.
     * @param oauth2SuccessHandlerProvider         OAuth 2.0 success handler issuing the HttpOnly refresh cookie.
     * @param oauth2FailureHandlerProvider         OAuth 2.0 failure handler sanitizing external errors.
     * @param allowedOriginsRaw                    comma-separated list of whitelisted CORS frontend origins.
     * @param metricsPublic                        whether Actuator metrics/prometheus are public ({@code true} in dev, {@code false} in prod).
     */
    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            RateLimitFilter rateLimitFilter,
            ErrorResponseWriter errorResponseWriter,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationRepositoryProvider,
            ObjectProvider<HttpCookieOAuth2AuthorizationRequestRepository> oauth2AuthRequestRepoProvider,
            ObjectProvider<OAuth2AuthenticationSuccessHandler> oauth2SuccessHandlerProvider,
            ObjectProvider<OAuth2AuthenticationFailureHandler> oauth2FailureHandlerProvider,
            @Value("${nextloot.cors.allowed-origins:http://localhost:3000}") String allowedOriginsRaw,
            @Value("${nextloot.security.observability.metrics-public:false}") boolean metricsPublic
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.errorResponseWriter = errorResponseWriter;
        this.clientRegistrationRepositoryProvider = clientRegistrationRepositoryProvider;
        this.oauth2AuthRequestRepoProvider = oauth2AuthRequestRepoProvider;
        this.oauth2SuccessHandlerProvider = oauth2SuccessHandlerProvider;
        this.oauth2FailureHandlerProvider = oauth2FailureHandlerProvider;
        this.allowedOrigins = Arrays.stream(allowedOriginsRaw.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        this.metricsPublic = metricsPublic;
    }

    /**
     * Configures the stateless HTTP security filter chain, OWASP headers, CORS, and endpoint authorization rules.
     * Route ordering is security-critical: {@code /api/v1/users/me} and {@code /api/v1/users/me/**}
     * MUST be declared before public {@code GET /api/v1/users/*}.
     *
     * @param http Spring Security {@link HttpSecurity} builder.
     * @return configured {@link SecurityFilterChain}.
     * @throws Exception if filter chain assembly fails.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .headers(headers -> headers
                        .contentTypeOptions(cto -> {})
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31_536_000))
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; img-src 'self' https: data:; "
                                        + "style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; "
                                        + "frame-ancestors 'none'"
                        ))
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                errorResponseWriter.write(
                                        response,
                                        "Debes iniciar sesión con un token válido para acceder a este recurso",
                                        request.getRequestURI(),
                                        HttpStatus.UNAUTHORIZED.value()
                                ))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                errorResponseWriter.write(
                                        response,
                                        "No tienes permisos suficientes para acceder a este recurso",
                                        request.getRequestURI(),
                                        HttpStatus.FORBIDDEN.value()
                                ))
                )
                .authorizeHttpRequests(auth -> {
                    // CORS preflight
                    auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();

                    // Auth & OAuth 2.0 endpoints (dev-login exists only in dev profile; refresh/logout validate cookies internally)
                    auth.requestMatchers(
                            "/api/v1/auth/providers",
                            "/api/v1/auth/dev-login",
                            "/api/v1/auth/refresh",
                            "/api/v1/auth/logout",
                            "/oauth2/**",
                            "/login/oauth2/**"
                    ).permitAll();

                    // IMPORTANT: /users/me/** MUST come BEFORE public GET /users/* so /me is never matched as {id}
                    auth.requestMatchers("/api/v1/users/me", "/api/v1/users/me/**").authenticated();

                    // Public marketplace read-only catalog & seller profiles
                    auth.requestMatchers(HttpMethod.GET,
                            "/api/v1/products",
                            "/api/v1/products/*",
                            "/api/v1/users/*",
                            "/api/v1/users/*/products"
                    ).permitAll();

                    // Swagger UI & OpenAPI (disabled in prod via application-prod.yaml)
                    auth.requestMatchers(
                            "/swagger-ui.html",
                            "/swagger-ui/**",
                            "/v3/api-docs/**"
                    ).permitAll();

                    // Actuator health probes remain public (show-details: never in prod)
                    auth.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll();

                    // Actuator metrics/prometheus restricted strictly to ROLE_ADMIN in production
                    if (metricsPublic) {
                        auth.requestMatchers("/actuator/info", "/actuator/metrics/**", "/actuator/prometheus").permitAll();
                    } else {
                        auth.requestMatchers("/actuator/info", "/actuator/metrics/**", "/actuator/prometheus")
                                .hasRole("ADMIN");
                    }

                    // All remaining endpoints require a valid authenticated JWT
                    auth.anyRequest().authenticated();
                });

        // Strategy + Fallback: enable stateless OAuth 2.0 login only when provider credentials are configured.
        ClientRegistrationRepository clientRepo = clientRegistrationRepositoryProvider.getIfAvailable();
        HttpCookieOAuth2AuthorizationRequestRepository authReqRepo = oauth2AuthRequestRepoProvider.getIfAvailable();
        OAuth2AuthenticationSuccessHandler successHandler = oauth2SuccessHandlerProvider.getIfAvailable();
        OAuth2AuthenticationFailureHandler failureHandler = oauth2FailureHandlerProvider.getIfAvailable();

        if (clientRepo != null && authReqRepo != null && successHandler != null && failureHandler != null) {
            http.oauth2Login(oauth2 -> oauth2
                    .authorizationEndpoint(ep -> ep.authorizationRequestRepository(authReqRepo))
                    .successHandler(successHandler)
                    .failureHandler(failureHandler)
            );
        }

        return http
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    /**
     * Configures strict CORS origin whitelisting with {@code allowCredentials=true} so the
     * Next.js frontend can send and receive the {@code HttpOnly} refresh cookie across origins.
     *
     * @return configured {@link CorsConfigurationSource}.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Accept",
                "Idempotency-Key",
                "X-Request-Id"
        ));
        config.setExposedHeaders(List.of("X-Request-Id", "Retry-After"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
