package com.rubdev476.nextloot.shared.infrastructure.storage;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import com.rubdev476.nextloot.shared.domain.PayloadTooLargeException;
import org.springframework.stereotype.Component;

/**
 * Security validator inspecting the actual binary file signatures (Magic Bytes) and payload
 * size of uploaded images (OWASP API4 / Unrestricted File Upload defense).
 * Never trusts client-supplied file extensions or {@code Content-Type} headers alone:
 * verifies true JPEG, PNG, or WebP headers and enforces a strict 5 MB maximum size.
 */
@Component
public class ImageMagicBytesValidator {

    /** Maximum permitted image file size in bytes (5 MB). */
    public static final int MAX_IMAGE_SIZE_BYTES = 5 * 1024 * 1024;

    /** Standard PNG 8-byte binary header signature. */
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    /**
     * Validates that the uploaded image is non-empty, within the 5 MB limit, and starts with
     * genuine binary Magic Bytes for JPEG, PNG, or WebP.
     *
     * @param request image upload request to inspect.
     * @return detected canonical MIME type ({@code image/jpeg}, {@code image/png}, or {@code image/webp}).
     * @throws BadRequestException      if the file is null, empty, or has forged/unsupported Magic Bytes.
     * @throws PayloadTooLargeException if the file exceeds the 5 MB business limit.
     */
    public String validateAndDetectMimeType(ImageUploadRequest request) {
        if (request == null || request.isEmpty()) {
            throw new BadRequestException("El archivo de imagen es obligatorio y no puede estar vacío");
        }

        if (request.sizeInBytes() > MAX_IMAGE_SIZE_BYTES) {
            throw new PayloadTooLargeException("El archivo excede el tamaño máximo permitido de 5 MB");
        }

        byte[] bytes = request.content();
        if (isJpeg(bytes)) {
            return "image/jpeg";
        }
        if (isPng(bytes)) {
            return "image/png";
        }
        if (isWebp(bytes)) {
            return "image/webp";
        }

        throw new BadRequestException(
                "Formato de imagen inválido. Solo se permiten archivos reales JPEG, PNG o WebP"
        );
    }

    /**
     * Checks whether the byte array starts with the JPEG SOI + marker signature ({@code FF D8 FF}).
     *
     * @param bytes raw file bytes.
     * @return {@code true} if valid JPEG Magic Bytes are present.
     */
    private boolean isJpeg(byte[] bytes) {
        return bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF;
    }

    /**
     * Checks whether the byte array matches the exact 8-byte PNG signature.
     *
     * @param bytes raw file bytes.
     * @return {@code true} if valid PNG Magic Bytes are present.
     */
    private boolean isPng(byte[] bytes) {
        if (bytes.length < PNG_SIGNATURE.length) {
            return false;
        }
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (bytes[i] != PNG_SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Checks whether the byte array matches the RIFF/WEBP container header
     * ({@code RIFF} at bytes 0..3 and {@code WEBP} at bytes 8..11).
     *
     * @param bytes raw file bytes.
     * @return {@code true} if valid WebP Magic Bytes are present.
     */
    private boolean isWebp(byte[] bytes) {
        return bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
    }
}
