package com.rubdev476.nextloot.product.application;

import com.rubdev476.nextloot.product.domain.Money;
import com.rubdev476.nextloot.product.domain.Product;
import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductCategory;
import com.rubdev476.nextloot.product.domain.ProductRepositoryPort;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.ImageCategory;
import com.rubdev476.nextloot.shared.domain.ImageStoragePort;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import com.rubdev476.nextloot.shared.infrastructure.observability.BusinessMetrics;
import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserRepositoryPort;
import com.rubdev476.nextloot.user.domain.UserType;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductUseCasesTest {

    @Mock
    private ProductRepositoryPort productRepository;

    @Mock
    private UserRepositoryPort userRepository;

    @Mock
    private ImageStoragePort imageStoragePort;

    private SimpleMeterRegistry meterRegistry;
    private BusinessMetrics businessMetrics;

    private CreateProductUseCase createProductUseCase;
    private UpdateProductUseCase updateProductUseCase;
    private DeleteProductUseCase deleteProductUseCase;
    private PurchaseProductUseCase purchaseProductUseCase;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        businessMetrics = new BusinessMetrics(meterRegistry);
        createProductUseCase = new CreateProductUseCase(productRepository, userRepository, imageStoragePort, businessMetrics);
        updateProductUseCase = new UpdateProductUseCase(productRepository, userRepository, imageStoragePort, businessMetrics);
        deleteProductUseCase = new DeleteProductUseCase(productRepository, userRepository, businessMetrics);
        purchaseProductUseCase = new PurchaseProductUseCase(productRepository, userRepository, businessMetrics);
    }

    private User createProviderUser(String email) {
        User user = User.registerFromOAuth(new OAuthUserProfile(AuthProvider.GOOGLE, email, email, "Seller", null));
        user.updateOwnProfile("Seller", "+52 55 1234 5678", UserType.EMPRESA, EnumSet.of(Role.ROLE_CLIENTE, Role.ROLE_PROVEEDOR));
        return user;
    }

    private User createClientOnlyUser(String email) {
        return User.registerFromOAuth(new OAuthUserProfile(AuthProvider.GOOGLE, email, email, "Buyer", null));
    }

    @Test
    void createProduct_savesAndIncrementsMetric_whenProviderValid() {
        User seller = createProviderUser("seller@nextloot.io");
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        ImageUploadRequest img = new ImageUploadRequest("gpu.png", "image/png", png, ImageCategory.PRODUCT);

        when(userRepository.findById(seller.getId())).thenReturn(Optional.of(seller));
        when(imageStoragePort.uploadImage(img)).thenReturn("https://images.unsplash.com/gpu");
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductView created = createProductUseCase.execute(seller.getId(), new CreateProductCommand(
                "RTX 4080 Super",
                "Tarjeta nueva sellada en caja original.",
                new BigDecimal("999.00"),
                "CDMX",
                ProductCategory.TARJETAS_GRAFICAS,
                ProductAvailability.DISPONIBLE,
                img
        ));

        assertThat(created.name()).isEqualTo("RTX 4080 Super");
        assertThat(created.seller().id()).isEqualTo(seller.getId());
        assertThat(meterRegistry.get("nextloot.products.created").counter().count()).isEqualTo(1.0);
    }

    @Test
    void createProduct_throwsForbidden_whenUserLacksProviderRole() {
        User clientOnly = createClientOnlyUser("buyer@nextloot.io");
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        ImageUploadRequest img = new ImageUploadRequest("gpu.png", "image/png", png, ImageCategory.PRODUCT);
        when(userRepository.findById(clientOnly.getId())).thenReturn(Optional.of(clientOnly));

        assertThatThrownBy(() -> createProductUseCase.execute(clientOnly.getId(), new CreateProductCommand(
                "RTX 4080", "Desc valida de prueba", new BigDecimal("800"), "CDMX",
                ProductCategory.TARJETAS_GRAFICAS, null, img
        )))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("PROVEEDOR");
    }

    @Test
    void updateDetails_recordsBolaMetricAndThrowsForbidden_whenNonOwnerAttemptsEdit() {
        User owner = createProviderUser("owner@nextloot.io");
        User attacker = createProviderUser("attacker@nextloot.io");
        Product product = Product.create(
                owner.getId(), "Monitor OLED", "Panel 240Hz excelente estado",
                Money.of(new BigDecimal("580")), "Monterrey", "https://img/m.jpg",
                ProductCategory.MONITORES_Y_PANTALLAS, ProductAvailability.DISPONIBLE
        );

        when(userRepository.findById(attacker.getId())).thenReturn(Optional.of(attacker));
        when(productRepository.findActiveById(product.getId())).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> updateProductUseCase.updateDetails(
                attacker.getId(),
                product.getId(),
                new UpdateProductCommand("Hacked Price", null, new BigDecimal("1.00"), null, null, null, null)
        ))
                .isInstanceOf(ForbiddenOperationException.class);

        assertThat(meterRegistry.get("nextloot.security.bola.blocked").counter().count()).isEqualTo(1.0);
    }

    @Test
    void purchaseProduct_locksRowAndMarksAgotado_whenValidBuyerPurchases() {
        User seller = createProviderUser("seller@nextloot.io");
        User buyer = createClientOnlyUser("buyer@nextloot.io");
        Product product = Product.create(
                seller.getId(), "Steam Deck OLED", "Consola 1TB con dock",
                Money.of(new BigDecimal("520")), "Querétaro", "https://img/sd.jpg",
                ProductCategory.CONSOLAS_Y_VIDEOJUEGOS, ProductAvailability.DISPONIBLE
        );

        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(userRepository.findById(seller.getId())).thenReturn(Optional.of(seller));
        when(productRepository.findActiveByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductView result = purchaseProductUseCase.execute(buyer.getId(), product.getId());

        assertThat(result.availability()).isEqualTo(ProductAvailability.AGOTADO);
        assertThat(result.buyerId()).isEqualTo(buyer.getId());
        verify(productRepository).findActiveByIdForUpdate(product.getId());
        assertThat(meterRegistry.get("nextloot.products.purchased").counter().count()).isEqualTo(1.0);
    }

    @Test
    void deleteProduct_softDeletesAndSaves_whenOwnerDeletes() {
        User owner = createProviderUser("owner2@nextloot.io");
        Product product = Product.create(
                owner.getId(), "Mouse Wireless", "60 gramos sensor HERO 2",
                Money.of(new BigDecimal("115")), "CDMX", "https://img/m.jpg",
                ProductCategory.PERIFERICOS_Y_ACCESORIOS, ProductAvailability.DISPONIBLE
        );
        when(userRepository.findById(owner.getId())).thenReturn(Optional.of(owner));
        when(productRepository.findActiveById(product.getId())).thenReturn(Optional.of(product));

        deleteProductUseCase.execute(owner.getId(), product.getId());

        assertThat(product.isDeleted()).isTrue();
        verify(productRepository).save(product);
    }
}
