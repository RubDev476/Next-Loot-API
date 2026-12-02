package com.rubdev476.nextloot.shared.infrastructure.storage;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ImageCategory;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlaceholderImageStorageAdapterTest {

    private final PlaceholderImageStorageAdapter adapter =
            new PlaceholderImageStorageAdapter(new ImageMagicBytesValidator());

    @Test
    void uploadImage_returnsAvatarPlaceholder_whenValidAvatarUploaded() {
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        ImageUploadRequest request = new ImageUploadRequest("me.png", "image/png", pngBytes, ImageCategory.AVATAR);

        String url = adapter.uploadImage(request);

        assertThat(url).isEqualTo(PlaceholderImageStorageAdapter.DEFAULT_AVATAR_URL);
        assertThat(adapter.isCloudStorageActive()).isFalse();
    }

    @Test
    void uploadImage_returnsProductPlaceholder_whenValidProductImageUploaded() {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        ImageUploadRequest request = new ImageUploadRequest("rtx.jpg", "image/jpeg", jpegBytes, ImageCategory.PRODUCT);

        String url = adapter.uploadImage(request);

        assertThat(url).isEqualTo(PlaceholderImageStorageAdapter.DEFAULT_PRODUCT_URL);
    }

    @Test
    void uploadImage_rejectsSpoofedFile_evenInFallbackMode() {
        byte[] spoofed = "NOT_AN_IMAGE".getBytes(StandardCharsets.UTF_8);
        ImageUploadRequest request = new ImageUploadRequest("fake.png", "image/png", spoofed, ImageCategory.AVATAR);

        assertThatThrownBy(() -> adapter.uploadImage(request))
                .isInstanceOf(BadRequestException.class);
    }
}
