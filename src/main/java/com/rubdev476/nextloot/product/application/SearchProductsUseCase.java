package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductPageResult;
import com.rubdev476.nextloot.product.domain.ProductRepositoryPort;
import com.rubdev476.nextloot.product.domain.ProductSearchCriteria;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.shared.infrastructure.web.PageResponse;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Application Use Case powering public catalog search, public seller listings, and the
 * authenticated seller's own inventory view. Uses batch seller lookups ({@code findAllByIds})
 * to guarantee zero N+1 SQL queries when assembling paginated product cards.
 */
@Service
public class SearchProductsUseCase {

    private final ProductRepositoryPort productRepository;
    private final UserRepositoryPort userRepository;

    /**
     * Creates the use case with constructor-injected repository ports.
     *
     * @param productRepository outbound product repository port.
     * @param userRepository    outbound user repository port.
     */
    public SearchProductsUseCase(
            ProductRepositoryPort productRepository,
            UserRepositoryPort userRepository
    ) {
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    /**
     * Executes a filtered, sorted, and paginated search over active marketplace listings.
     *
     * @param criteria validated search criteria with OWASP API4 pagination cap.
     * @return paginated {@link PageResponse} of {@link ProductView} records.
     */
    @Transactional(readOnly = true)
    public PageResponse<ProductView> searchPublicCatalog(ProductSearchCriteria criteria) {
        ProductPageResult pageResult = productRepository.searchActive(criteria);
        List<ProductView> views = enrichWithSellers(pageResult.content());

        return new PageResponse<>(
                views,
                pageResult.page(),
                pageResult.size(),
                pageResult.totalElements(),
                pageResult.totalPages(),
                pageResult.first(),
                pageResult.last()
        );
    }

    /**
     * Lists currently available public products published by a specific seller.
     *
     * @param sellerId seller public UUID.
     * @return list of available seller listings.
     * @throws ResourceNotFoundException if the seller does not exist or is disabled.
     */
    @Transactional(readOnly = true)
    public List<ProductView> getSellerPublicProducts(UUID sellerId) {
        User seller = userRepository.findById(sellerId)
                .filter(User::isEnabled)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        return productRepository.findActiveBySellerId(seller.getId(), false).stream()
                .map(product -> ProductView.from(product, seller))
                .toList();
    }

    /**
     * Lists all non-deleted products owned by the authenticated provider, including
     * {@code AGOTADO} and {@code PROXIMAMENTE} items for inventory management.
     *
     * @param authenticatedUserId UUID of the authenticated user.
     * @return list of the provider's own listings.
     * @throws ForbiddenOperationException if the actor does not hold {@code ROLE_PROVEEDOR}.
     */
    @Transactional(readOnly = true)
    public List<ProductView> getOwnProducts(UUID authenticatedUserId) {
        User seller = userRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));

        seller.assertEnabled();
        if (!seller.isProvider()) {
            throw new ForbiddenOperationException("Necesitas el rol PROVEEDOR para gestionar tus publicaciones");
        }

        return productRepository.findActiveBySellerId(seller.getId(), true).stream()
                .map(product -> ProductView.from(product, seller))
                .toList();
    }

    /**
     * Batch-loads all sellers referenced by a page of products in a single SQL query.
     *
     * @param products list of domain products.
     * @return enriched {@link ProductView} list.
     */
    private List<ProductView> enrichWithSellers(List<Product> products) {
        if (products.isEmpty()) {
            return List.of();
        }
        Set<UUID> sellerIds = products.stream()
                .map(Product::getSellerId)
                .collect(Collectors.toSet());
        Map<UUID, User> sellersById = userRepository.findAllByIds(sellerIds);

        return products.stream()
                .map(product -> ProductView.from(product, sellersById.get(product.getSellerId())))
                .toList();
    }
}
