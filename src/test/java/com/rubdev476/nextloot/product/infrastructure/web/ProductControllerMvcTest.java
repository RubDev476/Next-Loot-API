package com.rubdev476.nextloot.product.infrastructure.web;

import com.rubdev476.nextloot.auth.infrastructure.jwt.JwtAuthenticationFilter;
import com.rubdev476.nextloot.product.application.CreateProductUseCase;
import com.rubdev476.nextloot.product.application.DeleteProductUseCase;
import com.rubdev476.nextloot.product.application.GetProductUseCase;
import com.rubdev476.nextloot.product.application.OwnProductView;
import com.rubdev476.nextloot.product.application.ProductView;
import com.rubdev476.nextloot.product.application.SearchProductsUseCase;
import com.rubdev476.nextloot.product.application.SellerSummaryView;
import com.rubdev476.nextloot.product.application.UpdateProductUseCase;
import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductCategory;
import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.CurrentUserProvider;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.shared.infrastructure.idempotency.IdempotencyService;
import com.rubdev476.nextloot.shared.infrastructure.security.RateLimitFilter;
import com.rubdev476.nextloot.shared.infrastructure.web.ApiResponse;
import com.rubdev476.nextloot.shared.infrastructure.web.GlobalExceptionHandler;
import com.rubdev476.nextloot.shared.infrastructure.web.PageResponse;
import com.rubdev476.nextloot.user.domain.UserType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = ProductController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {JwtAuthenticationFilter.class, RateLimitFilter.class}
        )
)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class ProductControllerMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SearchProductsUseCase searchProductsUseCase;

    @MockitoBean
    private GetProductUseCase getProductUseCase;

    @MockitoBean
    private CreateProductUseCase createProductUseCase;

    @MockitoBean
    private UpdateProductUseCase updateProductUseCase;

    @MockitoBean
    private DeleteProductUseCase deleteProductUseCase;

    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    @MockitoBean
    private IdempotencyService idempotencyService;

    private ProductView sampleView(UUID productId, ProductAvailability availability, UUID buyerId) {
        SellerSummaryView seller = new SellerSummaryView(
                UUID.fromString("11111111-1111-4111-8111-111111111101"),
                "Nexus Tech Hardware",
                "contacto@nexustech.io",
                "+52 55 4912 8841",
                "https://img/seller.jpg",
                UserType.EMPRESA,
                true
        );
        return new ProductView(
                productId,
                "NVIDIA GeForce RTX 4070 Ti Super",
                "Excelente estado",
                new BigDecimal("749.00"),
                "CDMX",
                "https://img/gpu.jpg",
                ProductCategory.TARJETAS_GRAFICAS,
                availability,
                0L,
                buyerId,
                seller,
                Instant.now(),
                Instant.now()
        );
    }

    @Test
    void searchProducts_returns200PaginatedCatalog_whenValidParams() throws Exception {
        UUID productId = UUID.fromString("22222222-2222-4222-8222-222222222201");
        PageResponse<ProductView> page = new PageResponse<>(
                List.of(sampleView(productId, ProductAvailability.DISPONIBLE, null)),
                0, 12, 1L, 1, true, true
        );
        when(searchProductsUseCase.searchPublicCatalog(any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/products").param("q", "RTX").param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].name").value("NVIDIA GeForce RTX 4070 Ti Super"));
    }

    @Test
    void searchProducts_returns400_whenPageSizeExceedsMaxCap50() throws Exception {
        mockMvc.perform(get("/api/v1/products").param("size", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void getProductById_returns404_whenNotFound() throws Exception {
        UUID missingId = UUID.randomUUID();
        when(getProductUseCase.execute(missingId))
                .thenThrow(new ResourceNotFoundException("Producto no encontrado"));

        mockMvc.perform(get("/api/v1/products/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Producto no encontrado"));
    }

    @Test
    void updateProduct_returns403_whenBolaOwnershipViolationOccurs() throws Exception {
        UUID productId = UUID.randomUUID();
        UUID attackerId = UUID.randomUUID();
        when(currentUserProvider.getCurrentUserId()).thenReturn(attackerId);
        when(updateProductUseCase.updateDetails(eq(attackerId), eq(productId), any()))
                .thenThrow(new ForbiddenOperationException("No tienes permiso para modificar este producto"));

        mockMvc.perform(patch("/api/v1/products/{id}", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "price": 1.00 }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void deleteProduct_returns200_whenOwnerSoftDeletes() throws Exception {
        UUID productId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        when(currentUserProvider.getCurrentUserId()).thenReturn(ownerId);

        mockMvc.perform(delete("/api/v1/products/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.message").value("Producto eliminado exitosamente"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void createProduct_returns201WithoutSellerObject_whenValidMultipartRequest() throws Exception {
        UUID sellerId = UUID.fromString("11111111-1111-4111-8111-111111111101");
        UUID productId = UUID.randomUUID();
        when(currentUserProvider.getCurrentUserId()).thenReturn(sellerId);
        when(idempotencyService.execute(any(), eq(sellerId), any(), any(), eq(OwnProductView.class), any()))
                .thenAnswer(inv -> {
                    Supplier<ResponseEntity<ApiResponse<OwnProductView>>> supplier = inv.getArgument(5);
                    return supplier.get();
                });
        when(createProductUseCase.execute(eq(sellerId), any()))
                .thenReturn(new OwnProductView(
                        productId,
                        "RTX 4080 Super",
                        "Tarjeta nueva sellada",
                        new BigDecimal("999.00"),
                        "CDMX",
                        "https://img/gpu.jpg",
                        ProductCategory.TARJETAS_GRAFICAS,
                        ProductAvailability.DISPONIBLE,
                        0L,
                        Instant.now(),
                        Instant.now()
                ));

        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile image = new MockMultipartFile("image", "gpu.png", "image/png", pngBytes);

        mockMvc.perform(multipart("/api/v1/products")
                        .file(image)
                        .param("name", "RTX 4080 Super")
                        .param("description", "Tarjeta nueva sellada")
                        .param("price", "999.00")
                        .param("location", "CDMX")
                        .param("category", "TARJETAS_GRAFICAS"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.data.id").value(productId.toString()))
                .andExpect(jsonPath("$.data.seller").doesNotExist())
                .andExpect(jsonPath("$.data.sellerId").doesNotExist());
    }

    @Test
    void updateProduct_returns409Conflict_whenOptimisticLockVersionIsStale() throws Exception {
        UUID productId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        when(currentUserProvider.getCurrentUserId()).thenReturn(ownerId);
        when(updateProductUseCase.updateDetails(eq(ownerId), eq(productId), any()))
                .thenThrow(new ConflictException("El producto fue modificado recientemente por otra operación. Recarga e intenta de nuevo"));

        mockMvc.perform(patch("/api/v1/products/{id}", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "price": 650.00, "expectedVersion": 0 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void createProduct_returns409Conflict_whenIdempotencyKeyReusedWithDifferentPayload() throws Exception {
        UUID sellerId = UUID.randomUUID();
        when(currentUserProvider.getCurrentUserId()).thenReturn(sellerId);
        when(idempotencyService.execute(eq("dup-key-1"), eq(sellerId), any(), any(), eq(OwnProductView.class), any()))
                .thenThrow(new ConflictException("La clave Idempotency-Key ya fue utilizada con una solicitud diferente"));

        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile image = new MockMultipartFile("image", "gpu.png", "image/png", pngBytes);

        mockMvc.perform(multipart("/api/v1/products")
                        .file(image)
                        .header("Idempotency-Key", "dup-key-1")
                        .param("name", "RTX 4090")
                        .param("description", "Payload modificado")
                        .param("price", "1599.00")
                        .param("location", "CDMX")
                        .param("category", "TARJETAS_GRAFICAS"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void ownerProductEndpoints_omitSellerObject_onMeProductsPatchAndPutImage() throws Exception {
        UUID ownerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        OwnProductView ownView = new OwnProductView(
                productId,
                "RTX 4080 Super",
                "Excelente estado",
                new BigDecimal("950.00"),
                "CDMX",
                "https://img/gpu.jpg",
                ProductCategory.TARJETAS_GRAFICAS,
                ProductAvailability.DISPONIBLE,
                1L,
                Instant.now(),
                Instant.now()
        );
        when(currentUserProvider.getCurrentUserId()).thenReturn(ownerId);
        when(searchProductsUseCase.getOwnProducts(ownerId)).thenReturn(List.of(ownView));
        when(updateProductUseCase.updateDetails(eq(ownerId), eq(productId), any())).thenReturn(ownView);
        when(updateProductUseCase.updateImage(eq(ownerId), eq(productId), any())).thenReturn(ownView);

        // GET /api/v1/users/me/products -> no seller object
        mockMvc.perform(get("/api/v1/users/me/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(productId.toString()))
                .andExpect(jsonPath("$.data[0].seller").doesNotExist());

        // PATCH /api/v1/products/{id} -> no seller object
        mockMvc.perform(patch("/api/v1/products/{id}", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "price": 950.00 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(productId.toString()))
                .andExpect(jsonPath("$.data.seller").doesNotExist());

        // PUT /api/v1/products/{id}/image -> no seller object
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile file = new MockMultipartFile("file", "gpu.png", "image/png", pngBytes);
        mockMvc.perform(multipart("/api/v1/products/{id}/image", productId)
                        .file(file)
                        .with(req -> {
                            req.setMethod("PUT");
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(productId.toString()))
                .andExpect(jsonPath("$.data.seller").doesNotExist());
    }
}
