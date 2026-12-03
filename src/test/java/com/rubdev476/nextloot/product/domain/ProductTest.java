package com.rubdev476.nextloot.product.domain;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductTest {

    private final UUID sellerId = UUID.randomUUID();
    private final UUID otherUserId = UUID.randomUUID();

    private Product sampleProduct() {
        return Product.create(
                sellerId,
                "NVIDIA RTX 4070 Ti Super",
                "Excelente estado, 4 meses de uso gaming 1440p.",
                Money.of(new BigDecimal("749.5")),
                "CDMX, Benito Juárez",
                "https://images.unsplash.com/photo-gpu",
                ProductCategory.TARJETAS_GRAFICAS,
                ProductAvailability.DISPONIBLE
        );
    }

    @Test
    void money_normalizesToTwoDecimals_andRejectsNonPositiveAmounts() {
        assertThat(Money.of(new BigDecimal("749.5")).amount()).isEqualByComparingTo("749.50");
        assertThatThrownBy(() -> Money.of(BigDecimal.ZERO)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> Money.of(new BigDecimal("-10"))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void assertOwnedBy_throwsForbidden_whenActorIsNotSeller() {
        Product product = sampleProduct();

        assertThatThrownBy(() -> product.assertOwnedBy(otherUserId))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("permiso");
    }

    @Test
    void updateDetails_throwsConflict_whenExpectedVersionMismatches() {
        Product product = sampleProduct();

        assertThatThrownBy(() -> product.updateDetails(
                sellerId, 5L, "Updated", null, null, null, null, null
        ))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("concurrente");
    }

    @Test
    void markPurchased_transitionsToAgotadoAndSetsBuyer_whenValidBuyer() {
        Product product = sampleProduct();

        product.markPurchased(otherUserId);

        assertThat(product.getAvailability()).isEqualTo(ProductAvailability.AGOTADO);
        assertThat(product.getBuyerId()).isEqualTo(otherUserId);
    }

    @Test
    void markPurchased_throwsConflict_whenSellerAttemptsSelfPurchase() {
        Product product = sampleProduct();

        assertThatThrownBy(() -> product.markPurchased(sellerId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("propio producto");
    }

    @Test
    void markPurchased_throwsConflict_whenProductAlreadySold() {
        Product product = sampleProduct();
        product.markPurchased(otherUserId);

        assertThatThrownBy(() -> product.markPurchased(UUID.randomUUID()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("disponible");
    }

    @Test
    void markDeleted_setsDeletedAtAndRejectsSubsequentEdits_whenOwnerDeletes() {
        Product product = sampleProduct();

        product.markDeleted(sellerId);

        assertThat(product.isDeleted()).isTrue();
        assertThatThrownBy(() -> product.updateDetails(sellerId, null, "New", null, null, null, null, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void searchCriteria_enforcesPaginationCapAndValidPriceRange() {
        assertThatThrownBy(() -> new ProductSearchCriteria(
                null, null, null, null, null, null, "newest", 0, 51
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("50");

        assertThatThrownBy(() -> new ProductSearchCriteria(
                null, null, new BigDecimal("500"), new BigDecimal("100"), null, null, "newest", 0, 12
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("precio mínimo");
    }
}
