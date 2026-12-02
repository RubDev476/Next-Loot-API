package com.rubdev476.nextloot.shared.infrastructure.storage;

import com.rubdev476.nextloot.shared.domain.ImageStoragePort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring conditional configuration implementing the Strategy + Fallback selection for
 * {@link ImageStoragePort}:
 * <ul>
 *   <li>Registers {@link CloudinaryImageStorageAdapter} when all three Cloudinary credentials
 *       are present and non-blank.</li>
 *   <li>Falls back to {@link PlaceholderImageStorageAdapter} otherwise so local development
 *       and testing work with zero external credentials.</li>
 * </ul>
 */
@Configuration
public class ImageStorageConfig {

    /**
     * Registers the real Cloudinary adapter when {@code nextloot.cloudinary.cloud-name},
     * {@code api-key}, and {@code api-secret} are all configured.
     *
     * @param cloudName           Cloudinary cloud name.
     * @param apiKey              Cloudinary API key.
     * @param apiSecret           Cloudinary API secret.
     * @param folder              root destination folder in Cloudinary.
     * @param magicBytesValidator binary Magic Bytes validator.
     * @return Cloudinary-backed {@link ImageStoragePort} bean.
     */
    @Bean
    @ConditionalOnExpression(
            "!'${nextloot.cloudinary.cloud-name:}'.isBlank() && " +
            "!'${nextloot.cloudinary.api-key:}'.isBlank() && " +
            "!'${nextloot.cloudinary.api-secret:}'.isBlank()"
    )
    public ImageStoragePort cloudinaryImageStorageAdapter(
            @Value("${nextloot.cloudinary.cloud-name}") String cloudName,
            @Value("${nextloot.cloudinary.api-key}") String apiKey,
            @Value("${nextloot.cloudinary.api-secret}") String apiSecret,
            @Value("${nextloot.cloudinary.folder:nextloot}") String folder,
            ImageMagicBytesValidator magicBytesValidator
    ) {
        return new CloudinaryImageStorageAdapter(cloudName, apiKey, apiSecret, folder, magicBytesValidator);
    }

    /**
     * Registers the Unsplash placeholder fallback adapter whenever no cloud storage bean exists.
     *
     * @param magicBytesValidator binary Magic Bytes validator.
     * @return placeholder {@link ImageStoragePort} bean.
     */
    @Bean
    @ConditionalOnMissingBean(ImageStoragePort.class)
    public ImageStoragePort placeholderImageStorageAdapter(ImageMagicBytesValidator magicBytesValidator) {
        return new PlaceholderImageStorageAdapter(magicBytesValidator);
    }
}
