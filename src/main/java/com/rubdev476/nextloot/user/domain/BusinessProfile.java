package com.rubdev476.nextloot.user.domain;

import com.rubdev476.nextloot.shared.domain.BadRequestException;

import java.net.URI;

/**
 * Immutable DDD Value Object (Java {@code record}) encapsulating public storefront details
 * exclusively valid for {@link UserType#EMPRESA} accounts.
 * Enforces field lengths and strict {@code http://}/{@code https://} URL scheme validation
 * to prevent {@code javascript:} / {@code data:} XSS payloads (OWASP).
 *
 * @param description   required store specialty / warranty summary (1..300 chars).
 * @param address       required physical pickup or store address (1..180 chars).
 * @param businessHours optional business hours label (max 120 chars).
 * @param websiteUrl    optional official store website or social URL ({@code http/https}, max 255 chars).
 */
public record BusinessProfile(
        String description,
        String address,
        String businessHours,
        String websiteUrl
) {

    private static final int MAX_DESCRIPTION_LENGTH = 300;
    private static final int MAX_ADDRESS_LENGTH = 180;
    private static final int MAX_HOURS_LENGTH = 120;
    private static final int MAX_WEBSITE_LENGTH = 255;

    /**
     * Compact constructor enforcing non-blank required fields, length bounds, and safe URL schemes.
     */
    public BusinessProfile {
        description = requireValidText(
                description,
                MAX_DESCRIPTION_LENGTH,
                "La descripción de la empresa es obligatoria y debe tener máximo 300 caracteres"
        );
        address = requireValidText(
                address,
                MAX_ADDRESS_LENGTH,
                "La dirección de la empresa es obligatoria y debe tener máximo 180 caracteres"
        );
        businessHours = normalizeOptional(
                businessHours,
                MAX_HOURS_LENGTH,
                "El horario de atención no puede exceder los 120 caracteres"
        );
        websiteUrl = normalizeAndValidateUrl(websiteUrl);
    }

    private static String requireValidText(String value, int maxLength, String errorMessage) {
        if (value == null) {
            throw new BadRequestException(errorMessage);
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw new BadRequestException(errorMessage);
        }
        return trimmed;
    }

    private static String normalizeOptional(String value, int maxLength, String errorMessage) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BadRequestException(errorMessage);
        }
        return trimmed;
    }

    /**
     * Validates that an optional website URL uses strictly {@code http} or {@code https}
     * with a non-empty host, rejecting unsafe schemes such as {@code javascript:}.
     *
     * @param rawUrl raw URL string (nullable/blank).
     * @return trimmed valid URL or {@code null}.
     */
    private static String normalizeAndValidateUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > MAX_WEBSITE_LENGTH) {
            throw new BadRequestException("La URL del sitio web no puede exceder los 255 caracteres");
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            boolean validScheme = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
            if (!validScheme || uri.getHost() == null || uri.getHost().isBlank()) {
                throw new BadRequestException("El sitio web debe ser una URL válida con http:// o https://");
            }
            return trimmed;
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("El sitio web debe ser una URL válida con http:// o https://");
        }
    }
}
