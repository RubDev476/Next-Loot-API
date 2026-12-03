package com.rubdev476.nextloot.shared.infrastructure.storage;

import com.rubdev476.nextloot.shared.domain.ImageCategory;
import com.rubdev476.nextloot.shared.domain.ImageStoragePort;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fallback Strategy + Adapter implementation of {@link ImageStoragePort} activated automatically
 * via {@code @ConditionalOnMissingBean} when Cloudinary credentials are not configured.
 * Still enforces the exact same binary Magic Bytes and 5 MB validation rules as production,
 * then returns a curated Unsplash HTTPS placeholder URL matching the requested {@link ImageCategory}.
 */
public class PlaceholderImageStorageAdapter implements ImageStoragePort {

    private static final Logger log = LoggerFactory.getLogger(PlaceholderImageStorageAdapter.class);

    /** Default Unsplash HTTPS avatar placeholder returned in fallback mode. */
    public static final String DEFAULT_AVATAR_URL =
            "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?auto=format&fit=crop&w=300&q=80";

    /** Default Unsplash HTTPS gaming/hardware placeholder returned in fallback mode. */
    public static final String DEFAULT_PRODUCT_URL =
            "https://images.unsplash.com/photo-1587202372775-e229f172b9d7?auto=format&fit=crop&w=800&q=80";

    private final ImageMagicBytesValidator magicBytesValidator;

    /**
     * Initializes the fallback storage adapter and logs that placeholder mode is active.
     *
     * @param magicBytesValidator binary Magic Bytes validator shared with production storage.
     */
    public PlaceholderImageStorageAdapter(ImageMagicBytesValidator magicBytesValidator) {
        this.magicBytesValidator = magicBytesValidator;
        log.info("Cloudinary credentials not configured -> using Unsplash placeholder image storage fallback");
    }

    /**
     * Validates binary Magic Bytes and returns a category-appropriate Unsplash placeholder URL.
     *
     * @param request immutable binary image upload request.
     * @return curated Unsplash placeholder URL.
     */
    @Override
    public String uploadImage(ImageUploadRequest request) {
        String detectedMime = magicBytesValidator.validateAndDetectMimeType(request);
        String placeholderUrl = request.category() == ImageCategory.AVATAR
                ? DEFAULT_AVATAR_URL
                : DEFAULT_PRODUCT_URL;

        log.info("Simulated upload for '{}' ({}, {} bytes, category={}, assetKey={}) -> returning Unsplash placeholder URL",
                request.originalFilename(), detectedMime, request.sizeInBytes(), request.category(), request.assetKey());
        return placeholderUrl;
    }

    /**
     * Reports that cloud storage is inactive (placeholder fallback mode).
     *
     * @return always {@code false}.
     */
    @Override
    public boolean isCloudStorageActive() {
        return false;
    }
}
