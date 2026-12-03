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
import com.rubdev476.nextloot.shared.domain.SecurityAuditEventType;
import com.rubdev476.nextloot.shared.domain.SecurityAuditPort;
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
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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

    @Mock
    private SecurityAuditPort securityAuditPort;

    private SimpleMeterRegistry meterRegistry;
    private BusinessMetrics businessMetrics;

    private CreateProductUseCase createProductUseCase;
    private UpdateProductUseCase updateProductUseCase;
    private DeleteProductUseCase deleteProductUseCase;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        businessMetrics = new BusinessMetrics(meterRegistry);
        createProductUseCase = new CreateProductUseCase(productRepository, userRepository, imageStoragePort, businessMetrics);
        updateProductUseCase = new UpdateProductUseCase(
                productRepository, userRepository, imageStoragePort, businessMetrics, securityAuditPort
        );
        deleteProductUseCase = new DeleteProductUseCase(
                productRepository, userRepository, businessMetrics, securityAuditPort
        );
    }

    private User createActiveUser(String email) {
        return User.registerFromOAuth(new OAuthUserProfile(AuthProvider.GOOGLE, email, email, "Gamer User", null));
    }

    private User createDisabledUser(String email) {
        Instant now = Instant.now();
        return User.reconstitute(
                UUID.randomUUID(),
                AuthProvider.GOOGLE,
                email,
                "Disabled User",
                email,
                null,
                null,
                false,
                UserType.PARTICULAR,
                null,
                false,
                true,
                false,
                EnumSet.of(Role.ROLE_USER),
                now,
                now
        );
    }

    @Test
    void createProduct_savesAndIncrementsMetric_whenAnyActiveRoleUserPublishes() {
        User seller = createActiveUser("seller@nextloot.io");
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        ImageUploadRequest img = new ImageUploadRequest("gpu.png", "image/png", png, ImageCategory.PRODUCT);

        when(userRepository.findById(seller.getId())).thenReturn(Optional.of(seller));
        when(imageStoragePort.uploadImage(any(ImageUploadRequest.class)))
                .thenReturn("https://images.unsplash.com/gpu");
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        CreatedProductView created = createProductUseCase.execute(seller.getId(), new CreateProductCommand(
                "RTX 4080 Super",
                "Tarjeta nueva sellada en caja original.",
                new BigDecimal("999.00"),
                "CDMX",
                ProductCategory.TARJETAS_GRAFICAS,
                ProductAvailability.DISPONIBLE,
                img
        ));

        assertThat(created.name()).isEqualTo("RTX 4080 Super");
        assertThat(created.price()).isEqualByComparingTo("999.00");
        assertThat(meterRegistry.get("nextloot.products.created").counter().count()).isEqualTo(1.0);
        verify(imageStoragePort).uploadImage(img.withAssetKey("product-" + created.id()));
    }

    @Test
    void createProduct_throwsForbidden_whenUserAccountDisabled() {
        User disabled = createDisabledUser("banned@nextloot.io");
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        ImageUploadRequest img = new ImageUploadRequest("gpu.png", "image/png", png, ImageCategory.PRODUCT);
        when(userRepository.findById(disabled.getId())).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> createProductUseCase.execute(disabled.getId(), new CreateProductCommand(
                "RTX 4080", "Desc valida de prueba", new BigDecimal("800"), "CDMX",
                ProductCategory.TARJETAS_GRAFICAS, null, img
        )))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("deshabilitada");
    }

    @Test
    void updateDetails_recordsBolaMetricAndThrowsForbidden_whenNonOwnerAttemptsEdit() {
        User owner = createActiveUser("owner@nextloot.io");
        User attacker = createActiveUser("attacker@nextloot.io");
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
        verify(securityAuditPort).record(
                eq(attacker.getId()),
                eq(SecurityAuditEventType.OWNERSHIP_VIOLATION),
                isNull(),
                any(String.class)
        );
    }

    @Test
    void deleteProduct_recordsBolaAuditAndThrowsForbidden_whenNonOwnerAttemptsDelete() {
        User owner = createActiveUser("owner3@nextloot.io");
        User attacker = createActiveUser("attacker3@nextloot.io");
        Product product = Product.create(
                owner.getId(), "Teclado Custom", "Switches lineales lubricados",
                Money.of(new BigDecimal("180")), "Guadalajara", "https://img/k.jpg",
                ProductCategory.PERIFERICOS_Y_ACCESORIOS, ProductAvailability.DISPONIBLE
        );
        when(userRepository.findById(attacker.getId())).thenReturn(Optional.of(attacker));
        when(productRepository.findActiveById(product.getId())).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> deleteProductUseCase.execute(attacker.getId(), product.getId()))
                .isInstanceOf(ForbiddenOperationException.class);

        assertThat(meterRegistry.get("nextloot.security.bola.blocked").counter().count()).isEqualTo(1.0);
        verify(securityAuditPort).record(
                eq(attacker.getId()),
                eq(SecurityAuditEventType.OWNERSHIP_VIOLATION),
                isNull(),
                any(String.class)
        );
    }

    @Test
    void deleteProduct_softDeletesAndSaves_whenOwnerDeletes() {
        User owner = createActiveUser("owner2@nextloot.io");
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
