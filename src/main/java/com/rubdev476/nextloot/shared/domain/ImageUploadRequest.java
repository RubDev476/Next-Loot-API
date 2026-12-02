package com.rubdev476.nextloot.shared.domain;

import java.util.Arrays;

/**
 * Immutable Value Object (Java {@code record}) encapsulating raw binary image upload data
 * in pure Java without coupling domain or application layers to Spring's {@code MultipartFile}
 * (Hexagonal Architecture).
 *
 * @param originalFilename    original client-supplied file name (for logging only; never trusted for validation).
 * @param declaredContentType client-supplied MIME header (advisory only; real type is verified via Magic Bytes).
 * @param content             defensively copied binary file payload.
 * @param category            domain image category ({@link ImageCategory#AVATAR} or {@link ImageCategory#PRODUCT}).
 */
public record ImageUploadRequest(
        String originalFilename,
        String declaredContentType,
        byte[] content,
        ImageCategory category
) {

    /**
     * Compact constructor applying defensive copying to preserve immutability of the byte array.
     */
    public ImageUploadRequest {
        content = content == null ? new byte[0] : Arrays.copyOf(content, content.length);
        if (category == null) {
            throw new BadRequestException("La categoría de imagen es obligatoria");
        }
    }

    /**
     * Returns a defensive copy of the raw binary payload.
     *
     * @return copy of image bytes.
     */
    @Override
    public byte[] content() {
        return Arrays.copyOf(content, content.length);
    }

    /**
     * Returns the byte length of the image payload.
     *
     * @return payload size in bytes.
     */
    public int sizeInBytes() {
        return content.length;
    }

    /**
     * Checks whether the image payload is empty.
     *
     * @return {@code true} if no bytes were provided.
     */
    public boolean isEmpty() {
        return content.length == 0;
    }
}
