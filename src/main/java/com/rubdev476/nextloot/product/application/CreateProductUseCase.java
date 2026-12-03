package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Money;
import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductRepositoryPort;
import com.rubdev476.nextloot.shared.domain.ImageStoragePort;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.shared.infrastructure.observability.BusinessMetrics;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Application Use Case publishing a new hardware/gaming product listing
 * ({@code POST /api/v1/products}). Any active authenticated member may publish listings;
 * validates image Magic Bytes via {@link ImageStoragePort}, persists the {@link Product}
 * aggregate, and increments the {@code nextloot.products.created} Micrometer counter.
 */
@Service
public class CreateProductUseCase {

    private static final Logger log = LoggerFactory.getLogger(CreateProductUseCase.class);

    private final ProductRepositoryPort productRepository;
    private final UserRepositoryPort userRepository;
    private final ImageStoragePort imageStoragePort;
    private final BusinessMetrics businessMetrics;

    /**
     * Creates the use case with constructor-injected domain ports and observability facade.
     *
     * @param productRepository outbound product repository port.
     * @param userRepository    outbound user repository port.
     * @param imageStoragePort  outbound image storage port (Magic Bytes + Cloudinary/Unsplash).
     * @param businessMetrics   Micrometer business counter facade.
     */
    public CreateProductUseCase(
            ProductRepositoryPort productRepository,
            UserRepositoryPort userRepository,
            ImageStoragePort imageStoragePort,
            BusinessMetrics businessMetrics
    ) {
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.imageStoragePort = imageStoragePort;
        this.businessMetrics = businessMetrics;
    }

    /**
     * Validates seller permissions, uploads the listing photo, and persists the new product.
     *
     * @param authenticatedUserId UUID of the authenticated seller (never taken from request payload).
     * @param command             validated product creation command.
     * @return created {@link CreatedProductView} containing only the product's own data.
     */
    @Transactional
    public CreatedProductView execute(UUID authenticatedUserId, CreateProductCommand command) {
        User seller = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        seller.assertEnabled();

        Money validatedPrice = Money.of(command.price());
        // Pre-generate product UUID so initial upload and future replacements overwrite the same Cloudinary asset.
        UUID productId = UUID.randomUUID();
        String uploadedImageUrl = imageStoragePort.uploadImage(
                command.image().withAssetKey("product-" + productId)
        );

        Product product = Product.createWithId(
                productId,
                seller.getId(),
                command.name(),
                command.description(),
                validatedPrice,
                command.location(),
                uploadedImageUrl,
                command.category(),
                command.availability()
        );

        Product saved = productRepository.save(product);
        businessMetrics.recordProductCreated();
        log.info("Created product={} by seller={} (category={}, price={})",
                saved.getId(), seller.getId(), saved.getCategory(), saved.getPrice().amount());

        return CreatedProductView.from(saved);
    }
}
