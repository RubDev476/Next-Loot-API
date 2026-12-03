package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Money;
import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductRepositoryPort;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.ImageStoragePort;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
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
 * Application Use Case executing seller product edits ({@code PATCH /api/v1/products/{id}})
 * and listing image replacements ({@code PUT /api/v1/products/{id}/image}).
 * Enforces {@code ROLE_PROVEEDOR}, domain ownership ({@code product.assertOwnedBy(actorId)}
 * against OWASP API1 BOLA/IDOR), optimistic locking ({@code @Version}), and Micrometer BOLA telemetry.
 */
@Service
public class UpdateProductUseCase {

    private static final Logger log = LoggerFactory.getLogger(UpdateProductUseCase.class);

    private final ProductRepositoryPort productRepository;
    private final UserRepositoryPort userRepository;
    private final ImageStoragePort imageStoragePort;
    private final BusinessMetrics businessMetrics;

    /**
     * Creates the use case with constructor-injected ports and observability facade.
     *
     * @param productRepository outbound product repository port.
     * @param userRepository    outbound user repository port.
     * @param imageStoragePort  outbound image storage port.
     * @param businessMetrics   Micrometer business &amp; security counter facade.
     */
    public UpdateProductUseCase(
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
     * Applies partial edits to a seller-owned product while verifying BOLA ownership and version.
     *
     * @param authenticatedUserId authenticated actor UUID.
     * @param productId           target product UUID.
     * @param command             partial update command.
     * @return updated {@link ProductView}.
     */
    @Transactional
    public ProductView updateDetails(UUID authenticatedUserId, UUID productId, UpdateProductCommand command) {
        User actor = requireEnabledProvider(authenticatedUserId);
        Product product = productRepository.findActiveById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));

        try {
            Money newPrice = command.price() != null ? Money.of(command.price()) : null;
            product.updateDetails(
                    actor.getId(),
                    command.expectedVersion(),
                    command.name(),
                    command.description(),
                    newPrice,
                    command.location(),
                    command.category(),
                    command.availability()
            );
        } catch (ForbiddenOperationException ex) {
            businessMetrics.recordBolaBlocked();
            log.warn("BOLA blocked on product update: actor={} attempted to modify product={} owned by seller={}",
                    actor.getId(), product.getId(), product.getSellerId());
            throw ex;
        }

        Product saved = productRepository.save(product);
        log.info("Updated product={} by owner={} (version={})",
                saved.getId(), actor.getId(), saved.getVersion());

        return ProductView.from(saved, actor);
    }

    /**
     * Replaces a product's image after verifying ownership and binary Magic Bytes.
     *
     * @param authenticatedUserId authenticated actor UUID.
     * @param productId           target product UUID.
     * @param imageRequest        immutable binary image upload request.
     * @return updated {@link ProductView}.
     */
    @Transactional
    public ProductView updateImage(UUID authenticatedUserId, UUID productId, ImageUploadRequest imageRequest) {
        User actor = requireEnabledProvider(authenticatedUserId);
        Product product = productRepository.findActiveById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));

        try {
            product.assertOwnedBy(actor.getId());
        } catch (ForbiddenOperationException ex) {
            businessMetrics.recordBolaBlocked();
            log.warn("BOLA blocked on product image update: actor={} attempted to modify product={} owned by seller={}",
                    actor.getId(), product.getId(), product.getSellerId());
            throw ex;
        }

        String uploadedUrl = imageStoragePort.uploadImage(imageRequest);
        product.updateImage(actor.getId(), uploadedUrl);

        Product saved = productRepository.save(product);
        log.info("Updated image for product={} by owner={}", saved.getId(), actor.getId());

        return ProductView.from(saved, actor);
    }

    private User requireEnabledProvider(UUID userId) {
        User actor = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        actor.assertEnabled();
        if (!actor.isProvider()) {
            throw new ForbiddenOperationException("Necesitas el rol PROVEEDOR para editar productos");
        }
        return actor;
    }
}
