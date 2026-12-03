package com.rubdev476.nextloot.auth.infrastructure.oauth2;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Stateless Adapter implementing Spring Security's {@link AuthorizationRequestRepository}
 * using a short-lived, HMAC-SHA256 signed {@code HttpOnly} cookie instead of server-side
 * {@code HttpSession} state (keeping the API 100% stateless across horizontal instances).
 * <p>
 * Serializes strictly via JSON (Jackson 3) + HMAC-SHA256 signature rather than Java native
 * {@code ObjectInputStream} deserialization to eliminate deserialization gadget vulnerabilities
 * (OWASP A08 — Software and Data Integrity Failures).
 */
@Component
public class HttpCookieOAuth2AuthorizationRequestRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    /** Short-lived cookie carrying the signed OAuth 2.0 authorization state + nonce during login redirect. */
    public static final String OAUTH2_AUTH_REQUEST_COOKIE = "nextloot_oauth2_auth_req";
    private static final Duration COOKIE_TTL = Duration.ofMinutes(3);
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final ObjectMapper objectMapper;
    private final byte[] signingKey;
    private final boolean secureCookie;

    /**
     * Initializes the stateless signed-cookie OAuth2 repository.
     *
     * @param objectMapper Jackson 3 mapper for safe JSON serialization.
     * @param jwtSecret    application HMAC secret (reused strictly with domain separation for cookie MAC).
     * @param secureCookie whether to mark the cookie {@code Secure} ({@code true} in prod, {@code false} in HTTP dev).
     */
    public HttpCookieOAuth2AuthorizationRequestRepository(
            ObjectMapper objectMapper,
            @Value("${nextloot.security.jwt.secret}") String jwtSecret,
            @Value("${nextloot.security.cookie.secure:false}") boolean secureCookie
    ) {
        this.objectMapper = objectMapper;
        this.signingKey = ("oauth2-cookie-mac:" + jwtSecret).getBytes(StandardCharsets.UTF_8);
        this.secureCookie = secureCookie;
    }

    /**
     * Loads and cryptographically verifies the signed OAuth 2.0 authorization request cookie.
     *
     * @param request incoming OAuth 2.0 callback HTTP request.
     * @return reconstructed {@link OAuth2AuthorizationRequest}, or {@code null} if missing/tampered.
     */
    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return readCookieValue(request, OAUTH2_AUTH_REQUEST_COOKIE)
                .map(this::deserializeAndVerify)
                .orElse(null);
    }

    /**
     * Persists the OAuth 2.0 authorization request (including {@code state} and OIDC {@code nonce})
     * inside an {@code HttpOnly} signed cookie valid for 3 minutes.
     *
     * @param authorizationRequest authorization request to persist (if {@code null}, clears the cookie).
     * @param request              current HTTP request.
     * @param response             current HTTP response.
     */
    @Override
    public void saveAuthorizationRequest(
            OAuth2AuthorizationRequest authorizationRequest,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        if (authorizationRequest == null) {
            clearAuthorizationRequestCookie(response);
            return;
        }
        String signedValue = serializeAndSign(authorizationRequest);
        ResponseCookie cookie = ResponseCookie.from(OAUTH2_AUTH_REQUEST_COOKIE, signedValue)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(COOKIE_TTL)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * Loads and immediately expires the temporary authorization request cookie on callback completion.
     *
     * @param request  incoming callback request.
     * @param response outgoing response receiving the clearing {@code Set-Cookie} header.
     * @return previously stored {@link OAuth2AuthorizationRequest}, or {@code null} if absent/invalid.
     */
    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        OAuth2AuthorizationRequest existing = loadAuthorizationRequest(request);
        clearAuthorizationRequestCookie(response);
        return existing;
    }

    /**
     * Explicitly clears the temporary OAuth 2.0 authorization request cookie ({@code Max-Age=0}).
     *
     * @param response outgoing HTTP response.
     */
    public void clearAuthorizationRequestCookie(HttpServletResponse response) {
        ResponseCookie cleared = ResponseCookie.from(OAUTH2_AUTH_REQUEST_COOKIE, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cleared.toString());
    }

    private String serializeAndSign(OAuth2AuthorizationRequest req) {
        StoredAuthRequest payload = new StoredAuthRequest(
                req.getAuthorizationUri(),
                req.getClientId(),
                req.getRedirectUri(),
                req.getScopes() != null ? new LinkedHashSet<>(req.getScopes()) : Set.of(),
                req.getState(),
                sanitizeStringMap(req.getAdditionalParameters()),
                sanitizeStringMap(req.getAttributes()),
                req.getAuthorizationRequestUri()
        );
        byte[] jsonBytes = objectMapper.writeValueAsBytes(payload);
        String encodedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(jsonBytes);
        String encodedMac = computeHmac(encodedPayload);
        return encodedPayload + "." + encodedMac;
    }

    private OAuth2AuthorizationRequest deserializeAndVerify(String cookieValue) {
        int dotIndex = cookieValue.indexOf('.');
        if (dotIndex <= 0 || dotIndex == cookieValue.length() - 1) {
            return null;
        }
        String encodedPayload = cookieValue.substring(0, dotIndex);
        String providedMac = cookieValue.substring(dotIndex + 1);
        String expectedMac = computeHmac(encodedPayload);

        if (!MessageDigest.isEqual(
                providedMac.getBytes(StandardCharsets.UTF_8),
                expectedMac.getBytes(StandardCharsets.UTF_8))) {
            Logger log = LoggerFactory.getLogger(HttpCookieOAuth2AuthorizationRequestRepository.class);
            log.warn("Rejected tampered OAuth2 authorization request cookie");
            return null;
        }

        try {
            byte[] jsonBytes = Base64.getUrlDecoder().decode(encodedPayload);
            StoredAuthRequest stored = objectMapper.readValue(jsonBytes, StoredAuthRequest.class);

            Map<String, Object> additionalParams = new LinkedHashMap<>(stored.additionalParameters());
            Map<String, Object> attributes = new LinkedHashMap<>(stored.attributes());

            OAuth2AuthorizationRequest.Builder builder = OAuth2AuthorizationRequest.authorizationCode()
                    .authorizationUri(stored.authorizationUri())
                    .clientId(stored.clientId())
                    .redirectUri(stored.redirectUri())
                    .scopes(stored.scopes())
                    .state(stored.state())
                    .additionalParameters(additionalParams)
                    .attributes(attributes);

            if (stored.authorizationRequestUri() != null && !stored.authorizationRequestUri().isBlank()) {
                builder.authorizationRequestUri(stored.authorizationRequestUri());
            }
            return builder.build();
        } catch (RuntimeException ex) {
            Logger log = LoggerFactory.getLogger(HttpCookieOAuth2AuthorizationRequestRepository.class);
            log.debug("Failed to deserialize OAuth2 authorization request cookie: {}", ex.getMessage());
            return null;
        }
    }

    private String computeHmac(String input) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingKey, HMAC_ALGORITHM));
            byte[] signature = mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute HMAC for OAuth2 state cookie", ex);
        }
    }

    private static Map<String, String> sanitizeStringMap(Map<String, Object> source) {
        Map<String, String> result = new LinkedHashMap<>();
        if (source != null) {
            source.forEach((key, value) -> {
                if (key != null && value instanceof String strVal) {
                    result.put(key, strVal);
                }
            });
        }
        return result;
    }

    private static java.util.Optional<String> readCookieValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return java.util.Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return java.util.Optional.of(cookie.getValue().trim());
            }
        }
        return java.util.Optional.empty();
    }

    /**
     * Safe JSON DTO capturing strictly the primitive fields required to rebuild an
     * {@link OAuth2AuthorizationRequest} without Java native serialization.
     */
    record StoredAuthRequest(
            String authorizationUri,
            String clientId,
            String redirectUri,
            Set<String> scopes,
            String state,
            Map<String, String> additionalParameters,
            Map<String, String> attributes,
            String authorizationRequestUri
    ) {
    }
}
