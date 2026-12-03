package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductRepositoryPort;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
import com.rubdev476.nextloot.shared.infrastructure.observability.BusinessMetrics;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Application Use Case executing Soft Delete ({@code deleted_at = NOW()}) on an owner's
 * product ({@code DELETE /api/v1/products/{id}}). Enforces domain ownership ({@code assertOwnedBy})
 * while tracking blocked BOLA attempts via Micrometer.
 */
@Service
public class DeleteProductUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeleteProductUseCase.class);

    private final ProductRepositoryPort productRepository;
    private final UserRepositoryPort userRepository;
    private final BusinessMetrics businessMetrics;
    private final SecurityAuditPort securityAuditPort;

    /**
     * Creates the use case with constructor-injected ports and observability facade.
     *
     * @param productRepository outbound product repository port.
     * @param userRepository    outbound user repository port.
     * @param businessMetrics   Micrometer business &amp; security counter facade.
     * @param securityAuditPort outbound security audit port for recording BOLA violations.
     */
    public DeleteProductUseCase(
            ProductRepositoryPort productRepository,
            UserRepositoryPort userRepository,
            BusinessMetrics businessMetrics,
            SecurityAuditPort securityAuditPort
    ) {
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.businessMetrics = businessMetrics;
        this.securityAuditPort = securityAuditPort;
    }

    /**
     * Soft-deletes a product owned by the authenticated provider.
     *
     * @param authenticatedUserId authenticated actor UUID.
     * @param productId           target product UUID.
     */
    @Transactional
    public void execute(UUID authenticatedUserId, UUID productId) {
        User actor = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        actor.assertEnabled();

        Product product = productRepository.findActiveById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));

        try {
            product.markDeleted(actor.getId());
        } catch (ForbiddenOperationException ex) {
            businessMetrics.recordBolaBlocked();
            securityAuditPort.record(
                    actor.getId(),
                    SecurityAuditEventType.OWNERSHIP_VIOLATION,
                    null,
                    "Attempted to DELETE product=" + product.getId() + " owned by seller=" + product.getSellerId()
            );
            log.warn("BOLA blocked on product delete: actor={} attempted to delete product={} owned by seller={}",
                    actor.getId(), product.getId(), product.getSellerId());
            throw ex;
        }

        productRepository.save(product);
        log.info("Soft-deleted product={} by owner={}", product.getId(), actor.getId());
    }
}
