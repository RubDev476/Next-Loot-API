package com.rubdev476.nextloot.shared.domain;

import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable Value Object (Java {@code record}) encapsulating raw binary image upload data
 * in pure Java without coupling domain or application layers to Spring's {@code MultipartFile}
 * (Hexagonal Architecture).
 *
 * @param originalFilename    original client-supplied file name (for logging only; never trusted for validation).
 * @param declaredContentType client-supplied MIME header (advisory only; real type is verified via Magic Bytes).
 * @param content             defensively copied binary file payload.
 * @param category            domain image category ({@link ImageCategory#AVATAR} or {@link ImageCategory#PRODUCT}).
 * @param assetKey            optional deterministic storage identifier (e.g. {@code user-<uuid>} or {@code product-<uuid>})
 *                            so cloud storage overwrites previous images in place without leaving orphaned files.
 */
public record ImageUploadRequest(
        String originalFilename,
        String declaredContentType,
        byte[] content,
        ImageCategory category,
        String assetKey
) {

    /**
     * Compact constructor applying defensive copying to preserve immutability of the byte array
     * and normalizing optional {@code assetKey}.
     */
    public ImageUploadRequest {
        content = content == null ? new byte[0] : Arrays.copyOf(content, content.length);
        if (category == null) {
            throw new BadRequestException("La categoría de imagen es obligatoria");
        }
        assetKey = (assetKey == null || assetKey.isBlank()) ? null : assetKey.trim();
    }

    /**
     * Convenience constructor when no deterministic {@code assetKey} is assigned yet
     * (for example, at the REST boundary before a use case binds the entity UUID).
     *
     * @param originalFilename    original client file name.
     * @param declaredContentType advisory MIME type header.
     * @param content             raw binary image bytes.
     * @param category            target image category.
     */
    public ImageUploadRequest(
            String originalFilename,
            String declaredContentType,
            byte[] content,
            ImageCategory category
    ) {
        this(originalFilename, declaredContentType, content, category, null);
    }

    /**
     * Returns a copy of this request bound to a deterministic {@code assetKey} so subsequent
     * uploads overwrite the previous asset in cloud storage.
     *
     * @param newAssetKey deterministic asset key (e.g. {@code user-<uuid>}).
     * @return new immutable {@link ImageUploadRequest} with {@code assetKey} set.
     */
    public ImageUploadRequest withAssetKey(String newAssetKey) {
        return new ImageUploadRequest(originalFilename, declaredContentType, content, category, newAssetKey);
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

    /**
     * Value-based equality comparing the binary {@code content} array with {@link Arrays#equals}
     * (required for DDD Value Objects implemented as Java records containing array components).
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ImageUploadRequest other)) {
            return false;
        }
        return Objects.equals(originalFilename, other.originalFilename)
                && Objects.equals(declaredContentType, other.declaredContentType)
                && Arrays.equals(content, other.content)
                && category == other.category
                && Objects.equals(assetKey, other.assetKey);
    }

    /**
     * Value-based hash code consistent with {@link #equals(Object)}.
     */
    @Override
    public int hashCode() {
        int result = Objects.hash(originalFilename, declaredContentType, category, assetKey);
        return 31 * result + Arrays.hashCode(content);
    }

    /**
     * Concise string representation avoiding dumping raw image bytes into logs.
     */
    @Override
    public String toString() {
        return "ImageUploadRequest[originalFilename=" + originalFilename
                + ", declaredContentType=" + declaredContentType
                + ", sizeInBytes=" + content.length
                + ", category=" + category
                + ", assetKey=" + assetKey + "]";
    }
}
