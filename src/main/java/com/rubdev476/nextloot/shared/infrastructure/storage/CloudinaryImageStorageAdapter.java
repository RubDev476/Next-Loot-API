package com.rubdev476.nextloot.shared.infrastructure.storage;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ImageStoragePort;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * Production Strategy + Adapter implementation of {@link ImageStoragePort} backed by Cloudinary.
 * Activated conditionally by {@link ImageStorageConfig} only when all three Cloudinary credentials
 * are provided. Always validates binary Magic Bytes before uploading and sanitizes third-party
 * SDK errors so secrets or raw external diagnostics never leak to API clients.
 */
public class CloudinaryImageStorageAdapter implements ImageStoragePort {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryImageStorageAdapter.class);

    private final Cloudinary cloudinary;
    private final String baseFolder;
    private final ImageMagicBytesValidator magicBytesValidator;

    /**
     * Initializes the Cloudinary SDK client with HTTPS enforcement.
     *
     * @param cloudName           Cloudinary cloud identifier.
     * @param apiKey              Cloudinary API key.
     * @param apiSecret           Cloudinary API secret.
     * @param baseFolder          root Cloudinary folder (e.g. {@code nextloot}).
     * @param magicBytesValidator binary Magic Bytes validator.
     */
    public CloudinaryImageStorageAdapter(
            String cloudName,
            String apiKey,
            String apiSecret,
            String baseFolder,
            ImageMagicBytesValidator magicBytesValidator
    ) {
        this.cloudinary = new Cloudinary(ObjectUtils.asMap(
                "cloud_name", cloudName,
                "api_key", apiKey,
                "api_secret", apiSecret,
                "secure", true
        ));
        this.baseFolder = (baseFolder == null || baseFolder.isBlank())
                ? "nextloot"
                : baseFolder.trim().replaceAll("^/+|/+$", "");
        this.magicBytesValidator = magicBytesValidator;
        log.info("Cloudinary image storage ACTIVE (cloud='{}', baseFolder='{}')", cloudName, this.baseFolder);
    }

    /**
     * Validates binary image integrity via {@link ImageMagicBytesValidator} and uploads the
     * image bytes to Cloudinary under {@code <baseFolder>/<category>}. When {@code assetKey}
     * is present, configures a deterministic {@code public_id} with {@code overwrite=true}
     * and {@code invalidate=true} so previous versions are replaced in place without leaving
     * orphaned files.
     *
     * @param request immutable binary image upload request.
     * @return Cloudinary HTTPS {@code secure_url}.
     */
    @Override
    public String uploadImage(ImageUploadRequest request) {
        String detectedMime = magicBytesValidator.validateAndDetectMimeType(request);
        String targetFolder = baseFolder + "/" + request.category().subFolder();

        Map<String, Object> uploadOptions = new HashMap<>();
        uploadOptions.put("folder", targetFolder);
        uploadOptions.put("resource_type", "image");
        if (request.assetKey() != null) {
            // Deterministic public_id + overwrite prevents orphaned files when users update images.
            uploadOptions.put("public_id", request.assetKey());
            uploadOptions.put("overwrite", true);
            uploadOptions.put("invalidate", true);
            uploadOptions.put("unique_filename", false);
        }

        try {
            Map<?, ?> result = cloudinary.uploader().upload(request.content(), uploadOptions);
            Object secureUrl = result.get("secure_url");
            if (secureUrl == null || secureUrl.toString().isBlank()) {
                log.error("Cloudinary returned empty secure_url for file '{}'", request.originalFilename());
                throw new IllegalStateException("Error al procesar la imagen en el servicio de almacenamiento");
            }
            String url = secureUrl.toString();
            log.info("Uploaded '{}' ({}, {} bytes) to Cloudinary folder '{}' (assetKey={})",
                    request.originalFilename(), detectedMime, request.sizeInBytes(), targetFolder, request.assetKey());
            return url;
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            // Sanitize external SDK exceptions to avoid exposing API keys or upstream internals.
            log.error("Cloudinary upload failed for '{}': {}", request.originalFilename(), ex.getMessage(), ex);
            throw new IllegalStateException("No se pudo subir la imagen en este momento. Intenta nuevamente más tarde");
        }
    }

    /**
     * Reports that real Cloudinary storage is active.
     *
     * @return always {@code true}.
     */
    @Override
    public boolean isCloudStorageActive() {
        return true;
    }
}
