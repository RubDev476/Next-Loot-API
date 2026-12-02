package com.rubdev476.nextloot.shared.infrastructure.storage;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ImageCategory;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import com.rubdev476.nextloot.shared.domain.PayloadTooLargeException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageMagicBytesValidatorTest {

    private final ImageMagicBytesValidator validator = new ImageMagicBytesValidator();

    @Test
    void validateAndDetectMimeType_returnsJpeg_whenValidJpegMagicBytesProvided() {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        ImageUploadRequest request = new ImageUploadRequest("gpu.jpg", "image/jpeg", jpegBytes, ImageCategory.PRODUCT);

        String detected = validator.validateAndDetectMimeType(request);

        assertThat(detected).isEqualTo("image/jpeg");
    }

    @Test
    void validateAndDetectMimeType_returnsPng_whenValidPngMagicBytesProvided() {
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        ImageUploadRequest request = new ImageUploadRequest("avatar.png", "image/png", pngBytes, ImageCategory.AVATAR);

        String detected = validator.validateAndDetectMimeType(request);

        assertThat(detected).isEqualTo("image/png");
    }

    @Test
    void validateAndDetectMimeType_returnsWebp_whenValidWebpMagicBytesProvided() {
        byte[] webpBytes = new byte[]{
                'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
        };
        ImageUploadRequest request = new ImageUploadRequest("photo.webp", "image/webp", webpBytes, ImageCategory.AVATAR);

        String detected = validator.validateAndDetectMimeType(request);

        assertThat(detected).isEqualTo("image/webp");
    }

    @Test
    void validateAndDetectMimeType_throwsBadRequest_whenSpoofedScriptSentWithImageContentType() {
        byte[] fakeImage = "<script>alert('xss')</script>".getBytes(StandardCharsets.UTF_8);
        ImageUploadRequest request = new ImageUploadRequest("evil.jpg", "image/jpeg", fakeImage, ImageCategory.AVATAR);

        assertThatThrownBy(() -> validator.validateAndDetectMimeType(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("JPEG, PNG o WebP");
    }

    @Test
    void validateAndDetectMimeType_throwsBadRequest_whenPayloadEmpty() {
        ImageUploadRequest request = new ImageUploadRequest("empty.png", "image/png", new byte[0], ImageCategory.AVATAR);

        assertThatThrownBy(() -> validator.validateAndDetectMimeType(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("vacío");
    }

    @Test
    void validateAndDetectMimeType_throwsPayloadTooLarge_whenPayloadExceeds5Mb() {
        byte[] oversized = new byte[ImageMagicBytesValidator.MAX_IMAGE_SIZE_BYTES + 1];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;
        ImageUploadRequest request = new ImageUploadRequest("huge.jpg", "image/jpeg", oversized, ImageCategory.PRODUCT);

        assertThatThrownBy(() -> validator.validateAndDetectMimeType(request))
                .isInstanceOf(PayloadTooLargeException.class)
                .hasMessageContaining("5 MB");
    }
}
