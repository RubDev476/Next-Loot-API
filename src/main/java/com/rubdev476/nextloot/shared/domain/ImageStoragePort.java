package com.rubdev476.nextloot.shared.domain;

/**
 * Outbound Port (Hexagonal Architecture) abstracting image upload operations.
 * Implementations follow the Strategy + Fallback pattern: a real Cloudinary adapter when
 * credentials are configured, or a safe Unsplash placeholder adapter during local development.
 */
public interface ImageStoragePort {

    /**
     * Validates binary image integrity (Magic Bytes and size limit) and stores the image,
     * returning its publicly accessible HTTPS URL.
     *
     * @param request immutable binary image upload request.
     * @return secure HTTPS URL of the stored image.
     */
    String uploadImage(ImageUploadRequest request);

    /**
     * Indicates whether real cloud storage (Cloudinary) is active or the local fallback is in use.
     *
     * @return {@code true} if Cloudinary is active, {@code false} if using placeholder fallback.
     */
    boolean isCloudStorageActive();
}
