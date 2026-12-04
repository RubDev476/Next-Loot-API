package com.rubdev476.nextloot.shared.infrastructure.storage;

import com.rubdev476.nextloot.shared.domain.ImageStoragePort;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class ImageStorageConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ImageStorageConfig.class, ImageMagicBytesValidator.class);

    @Test
    void activatesUnsplashPlaceholderFallback_whenCloudinaryCredentialsMissing() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ImageStoragePort.class);
            ImageStoragePort port = context.getBean(ImageStoragePort.class);
            assertThat(port).isInstanceOf(PlaceholderImageStorageAdapter.class);
            assertThat(port.isCloudStorageActive()).isFalse();
        });
    }

    @Test
    void activatesCloudinaryAdapter_whenAllThreeCredentialsProvided() {
        contextRunner
                .withPropertyValues(
                        "nextloot.cloudinary.cloud-name=demo-cloud",
                        "nextloot.cloudinary.api-key=123456789",
                        "nextloot.cloudinary.api-secret=super-secret-value",
                        "nextloot.cloudinary.folder=next-loot"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(ImageStoragePort.class);
                    ImageStoragePort port = context.getBean(ImageStoragePort.class);
                    assertThat(port).isInstanceOf(CloudinaryImageStorageAdapter.class);
                    assertThat(port.isCloudStorageActive()).isTrue();
                });
    }
}
