package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductRepositoryPort;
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
 * Application Use Case executing an atomic peer-to-peer purchase
 * ({@code POST /api/v1/products/{id}/purchase}).
 * Acquires a PostgreSQL row-level write lock ({@code SELECT ... FOR UPDATE} via
 * {@link ProductRepositoryPort#findActiveByIdForUpdate(UUID)}) inside a single database
 * transaction so concurrent buyers can never double-purchase the same item.
 */
@Service
public class PurchaseProductUseCase {

    private static final Logger log = LoggerFactory.getLogger(PurchaseProductUseCase.class);

    private final ProductRepositoryPort productRepository;
    private final UserRepositoryPort userRepository;
    private final BusinessMetrics businessMetrics;

    /**
     * Creates the use case with constructor-injected ports and observability facade.
     *
     * @param productRepository outbound product repository port supporting pessimistic row locks.
     * @param userRepository    outbound user repository port.
     * @param businessMetrics   Micrometer business counter facade.
     */
    public PurchaseProductUseCase(
            ProductRepositoryPort productRepository,
            UserRepositoryPort userRepository,
            BusinessMetrics businessMetrics
    ) {
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.businessMetrics = businessMetrics;
    }

    /**
     * Locks the target product row, verifies buyer eligibility and non-self-purchase rules,
     * transitions {@code DISPONIBLE -> AGOTADO}, and records the purchase metric.
     *
     * @param authenticatedBuyerId UUID of the authenticated buyer.
     * @param productId            UUID of the product being purchased.
     * @return updated {@link ProductView} showing {@code AGOTADO} and {@code buyerId}.
     */
    @Transactional
    public ProductView execute(UUID authenticatedBuyerId, UUID productId) {
        User buyer = userRepository.findById(authenticatedBuyerId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        buyer.assertEnabled();

        // Acquire PostgreSQL FOR UPDATE row lock to serialize concurrent purchase attempts.
        Product product = productRepository.findActiveByIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));

        product.markPurchased(buyer.getId());
        Product saved = productRepository.save(product);

        User seller = userRepository.findById(saved.getSellerId())
                .orElseThrow(() -> new ResourceNotFoundException("Vendedor del producto no encontrado"));

        businessMetrics.recordProductPurchased();
        log.info("Atomically purchased product={} by buyer={} from seller={}",
                saved.getId(), buyer.getId(), seller.getId());

        return ProductView.from(saved, seller);
    }
}
