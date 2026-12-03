package com.rubdev476.nextloot.auth.infrastructure.jwt;

import com.rubdev476.nextloot.auth.domain.AuthenticatedPrincipal;
import com.rubdev476.nextloot.auth.domain.TokenServicePort;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Stateless Servlet Security Filter (Chain of Responsibility pattern) extracting and validating
 * {@code Authorization: Bearer <jwt>} headers on incoming requests.
 * Populates Spring Security's {@link SecurityContextHolder} with an {@link AuthenticatedPrincipal}
 * only when cryptographic verification succeeds; invalid or absent tokens leave the context
 * unauthenticated so protected endpoints trigger the standardized 401 JSON entry point.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenServicePort tokenService;

    /**
     * Creates the filter with constructor-injected token verification port.
     *
     * @param tokenService outbound cryptographic token verification port.
     */
    public JwtAuthenticationFilter(TokenServicePort tokenService) {
        this.tokenService = tokenService;
    }

    /**
     * Inspects the {@code Authorization} header and authenticates valid Bearer JWT requests.
     *
     * @param request     incoming HTTP servlet request.
     * @param response    outgoing HTTP servlet response.
     * @param filterChain remaining security filter chain.
     * @throws ServletException if downstream filter execution fails.
     * @throws IOException      if I/O fails.
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String rawToken = authHeader.substring(BEARER_PREFIX.length());
            Optional<AuthenticatedPrincipal> principalOpt = tokenService.parseAndValidateAccessToken(rawToken);

            if (principalOpt.isPresent()) {
                AuthenticatedPrincipal principal = principalOpt.get();
                List<SimpleGrantedAuthority> authorities = principal.roles().stream()
                        .map(role -> new SimpleGrantedAuthority(role.name()))
                        .toList();

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(principal, null, authorities);
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }

        filterChain.doFilter(request, response);
    }
}
