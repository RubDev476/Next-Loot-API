package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductRepositoryPort;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Application Use Case retrieving the full public detail of an active marketplace product
 * along with its seller information ({@code GET /api/v1/products/{id}}).
 */
@Service
public class GetProductUseCase {

    private final ProductRepositoryPort productRepository;
    private final UserRepositoryPort userRepository;

    /**
     * Creates the use case with constructor-injected repository ports.
     *
     * @param productRepository outbound product repository port.
     * @param userRepository    outbound user repository port.
     */
    public GetProductUseCase(
            ProductRepositoryPort productRepository,
            UserRepositoryPort userRepository
    ) {
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    /**
     * Loads a single non-deleted product by UUID and attaches its seller summary.
     *
     * @param productId public UUID of the product.
     * @return enriched {@link ProductView}.
     * @throws ResourceNotFoundException if the product does not exist or has been soft-deleted.
     */
    @Transactional(readOnly = true)
    public ProductView execute(UUID productId) {
        Product product = productRepository.findActiveById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));

        User seller = userRepository.findById(product.getSellerId())
                .orElseThrow(() -> new ResourceNotFoundException("Vendedor del producto no encontrado"));

        return ProductView.from(product, seller);
    }
}
