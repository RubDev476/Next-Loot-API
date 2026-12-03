package com.rubdev476.nextloot.product.infrastructure.web;

import com.rubdev476.nextloot.product.application.CreateProductCommand;
import com.rubdev476.nextloot.product.application.CreateProductUseCase;
import com.rubdev476.nextloot.product.application.DeleteProductUseCase;
import com.rubdev476.nextloot.product.application.GetProductUseCase;
import com.rubdev476.nextloot.product.application.ProductView;
import com.rubdev476.nextloot.product.application.PurchaseProductUseCase;
import com.rubdev476.nextloot.product.application.SearchProductsUseCase;
import com.rubdev476.nextloot.product.application.UpdateProductUseCase;
import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductCategory;
import com.rubdev476.nextloot.product.domain.ProductSearchCriteria;
import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.CurrentUserProvider;
import com.rubdev476.nextloot.shared.domain.ImageCategory;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import com.rubdev476.nextloot.shared.infrastructure.idempotency.IdempotencyService;
import com.rubdev476.nextloot.shared.infrastructure.web.ApiResponse;
import com.rubdev476.nextloot.shared.infrastructure.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Inbound REST Adapter (Hexagonal Architecture) exposing the marketplace product catalog,
 * seller inventory management, Soft Delete, Stripe-style {@code Idempotency-Key} mutations,
 * and atomic peer-to-peer purchase endpoints under {@code /api/v1}.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Products", description = "Catálogo público paginado, CRUD de vendedor, Soft Delete, idempotencia y compra atómica P2P")
public class ProductController {

    private final SearchProductsUseCase searchProductsUseCase;
    private final GetProductUseCase getProductUseCase;
    private final CreateProductUseCase createProductUseCase;
    private final UpdateProductUseCase updateProductUseCase;
    private final DeleteProductUseCase deleteProductUseCase;
    private final PurchaseProductUseCase purchaseProductUseCase;
    private final CurrentUserProvider currentUserProvider;
    private final IdempotencyService idempotencyService;

    /**
     * Creates the product controller with constructor-injected use cases, actor provider,
     * and idempotency coordinator.
     *
     * @param searchProductsUseCase  catalog and seller inventory search use case.
     * @param getProductUseCase      single product detail use case.
     * @param createProductUseCase   product creation use case.
     * @param updateProductUseCase   product edit and image update use case.
     * @param deleteProductUseCase   product Soft Delete use case.
     * @param purchaseProductUseCase atomic P2P purchase use case ({@code SELECT ... FOR UPDATE}).
     * @param currentUserProvider    outbound port resolving the authenticated actor UUID.
     * @param idempotencyService     Stripe-style idempotency coordinator for critical {@code POST} endpoints.
     */
    public ProductController(
            SearchProductsUseCase searchProductsUseCase,
            GetProductUseCase getProductUseCase,
            CreateProductUseCase createProductUseCase,
            UpdateProductUseCase updateProductUseCase,
            DeleteProductUseCase deleteProductUseCase,
            PurchaseProductUseCase purchaseProductUseCase,
            CurrentUserProvider currentUserProvider,
            IdempotencyService idempotencyService
    ) {
        this.searchProductsUseCase = searchProductsUseCase;
        this.getProductUseCase = getProductUseCase;
        this.createProductUseCase = createProductUseCase;
        this.updateProductUseCase = updateProductUseCase;
        this.deleteProductUseCase = deleteProductUseCase;
        this.purchaseProductUseCase = purchaseProductUseCase;
        this.currentUserProvider = currentUserProvider;
        this.idempotencyService = idempotencyService;
    }

    /**
     * Searches the public marketplace catalog with dynamic PostgreSQL filtering, whitelisted sorting,
     * and bounded pagination ({@code size <= 50}).
     *
     * @param q            optional free-text keyword matched against name, description, and location.
     * @param category     optional hardware category.
     * @param minPrice     optional minimum price filter.
     * @param maxPrice     optional maximum price filter.
     * @param availability optional availability filter.
     * @param sellerId     optional seller UUID filter.
     * @param sort         whitelisted sort token ({@code newest}, {@code oldest}, {@code price_asc}, {@code price_desc}).
     * @param page         zero-based page index.
     * @param size         page size (max 50).
     * @param request      HTTP servlet request.
     * @return standardized {@link ApiResponse} wrapping {@link PageResponse} of {@link ProductView}.
     */
    @GetMapping("/products")
    @Operation(
            summary = "Explorar catálogo público de productos",
            description = "Catálogo paginado (máx. 50 por página) con filtros dinámicos en PostgreSQL por texto, "
                    + "categoría, rango de precio, disponibilidad, vendedor y ordenamiento seguro."
    )
    public ResponseEntity<ApiResponse<PageResponse<ProductView>>> searchProducts(
            @Parameter(description = "Búsqueda por nombre, descripción o ubicación", example = "RTX")
            @RequestParam(required = false) String q,
            @Parameter(description = "Categoría de hardware")
            @RequestParam(required = false) ProductCategory category,
            @Parameter(description = "Precio mínimo en USD", example = "100")
            @RequestParam(required = false) BigDecimal minPrice,
            @Parameter(description = "Precio máximo en USD", example = "1000")
            @RequestParam(required = false) BigDecimal maxPrice,
            @Parameter(description = "Estado de disponibilidad")
            @RequestParam(required = false) ProductAvailability availability,
            @Parameter(description = "Filtrar por UUID de vendedor")
            @RequestParam(required = false) UUID sellerId,
            @Parameter(description = "Orden: newest, oldest, price_asc, price_desc", example = "newest")
            @RequestParam(defaultValue = "newest") String sort,
            @Parameter(description = "Número de página (base 0)", example = "0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Elementos por página (máx. 50)", example = "12")
            @RequestParam(defaultValue = "12") int size,
            HttpServletRequest request
    ) {
        ProductSearchCriteria criteria = new ProductSearchCriteria(
                q, category, minPrice, maxPrice, availability, sellerId, sort, page, size
        );
        PageResponse<ProductView> results = searchProductsUseCase.searchPublicCatalog(criteria);
        return ResponseEntity.ok(ApiResponse.ok(
                "Productos obtenidos exitosamente",
                request.getRequestURI(),
                results
        ));
    }

    /**
     * Returns detailed public information for a single active product listing.
     *
     * @param id      product public UUID.
     * @param request HTTP servlet request.
     * @return standardized {@link ApiResponse} wrapping {@link ProductView}.
     */
    @GetMapping("/products/{id}")
    @Operation(
            summary = "Obtener detalle de un producto",
            description = "Devuelve la información completa del producto activo junto con los datos públicos de su vendedor."
    )
    public ResponseEntity<ApiResponse<ProductView>> getProductById(
            @Parameter(description = "UUID del producto", example = "22222222-2222-4222-8222-222222222201")
            @PathVariable UUID id,
            HttpServletRequest request
    ) {
        ProductView product = getProductUseCase.execute(id);
        return ResponseEntity.ok(ApiResponse.ok(
                "Producto obtenido exitosamente",
                request.getRequestURI(),
                product
        ));
    }

    /**
     * Lists public available products published by a given seller.
     *
     * @param id      seller public UUID.
     * @param request HTTP servlet request.
     * @return standardized {@link ApiResponse} wrapping the seller's available listings.
     */
    @GetMapping("/users/{id}/products")
    @Operation(
            summary = "Listar publicaciones activas de un vendedor",
            description = "Devuelve los artículos disponibles publicados por un vendedor específico."
    )
    public ResponseEntity<ApiResponse<List<ProductView>>> getSellerPublicProducts(
            @Parameter(description = "UUID del vendedor", example = "11111111-1111-4111-8111-111111111101")
            @PathVariable UUID id,
            HttpServletRequest request
    ) {
        List<ProductView> products = searchProductsUseCase.getSellerPublicProducts(id);
        return ResponseEntity.ok(ApiResponse.ok(
                "Productos del vendedor obtenidos exitosamente",
                request.getRequestURI(),
                products
        ));
    }

    /**
     * Lists all non-deleted listings owned by the authenticated provider, including sold
     * ({@code AGOTADO}) and upcoming ({@code PROXIMAMENTE}) products.
     *
     * @param request HTTP servlet request.
     * @return standardized {@link ApiResponse} wrapping the provider's listings.
     */
    @GetMapping("/users/me/products")
    @Operation(
            summary = "Listar mis publicaciones (PROVEEDOR)",
            description = "Devuelve todas las publicaciones no eliminadas del vendedor autenticado (incluye AGOTADO y PROXIMAMENTE).",
            parameters = {
                    @Parameter(
                            name = "X-Dev-User-Id",
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Cabecera temporal de desarrollo (dev) para elegir vendedor sembrado",
                            example = "11111111-1111-4111-8111-111111111101"
                    )
            }
    )
    public ResponseEntity<ApiResponse<List<ProductView>>> getOwnProducts(HttpServletRequest request) {
        UUID actorId = currentUserProvider.getCurrentUserId();
        List<ProductView> products = searchProductsUseCase.getOwnProducts(actorId);
        return ResponseEntity.ok(ApiResponse.ok(
                "Tus productos fueron obtenidos exitosamente",
                request.getRequestURI(),
                products
        ));
    }

    /**
     * Publishes a new marketplace listing via {@code multipart/form-data} with Magic Bytes image
     * validation and optional Stripe-style {@code Idempotency-Key} deduplication.
     *
     * @param name           product title.
     * @param description    product description.
     * @param price          positive USD price.
     * @param location       seller location.
     * @param category       hardware category.
     * @param availability   optional initial availability (defaults to {@code DISPONIBLE}).
     * @param image          required product photo (JPEG, PNG, or WebP, max 5 MB).
     * @param idempotencyKey optional {@code Idempotency-Key} header preventing duplicate submissions.
     * @param request        HTTP servlet request.
     * @return HTTP 201 Created wrapping {@link ProductView} (or replayed cached response).
     */
    @PostMapping(value = "/products", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Publicar un nuevo producto (PROVEEDOR)",
            description = "Crea una publicación con validación real de Magic Bytes en la imagen. "
                    + "Soporta la cabecera opcional Idempotency-Key para evitar publicaciones duplicadas.",
            parameters = {
                    @Parameter(
                            name = "X-Dev-User-Id",
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Cabecera temporal de desarrollo (dev) para elegir vendedor sembrado",
                            example = "11111111-1111-4111-8111-111111111101"
                    ),
                    @Parameter(
                            name = IdempotencyService.IDEMPOTENCY_KEY_HEADER,
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Clave única de idempotencia (estilo Stripe) para evitar duplicados en reintentos"
                    )
            }
    )
    public ResponseEntity<ApiResponse<ProductView>> createProduct(
            @RequestParam("name") String name,
            @RequestParam("description") String description,
            @RequestParam("price") BigDecimal price,
            @RequestParam("location") String location,
            @RequestParam("category") ProductCategory category,
            @RequestParam(value = "availability", required = false) ProductAvailability availability,
            @RequestParam("image") MultipartFile image,
            @RequestHeader(value = IdempotencyService.IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            HttpServletRequest request
    ) {
        UUID actorId = currentUserProvider.getCurrentUserId();
        ImageUploadRequest imageRequest = toImageUploadRequest(image);
        CreateProductCommand command = new CreateProductCommand(
                name, description, price, location, category, availability, imageRequest
        );

        String canonicalPayload = buildCreateProductFingerprint(command);

        return idempotencyService.execute(
                idempotencyKey,
                actorId,
                "POST /api/v1/products",
                canonicalPayload,
                ProductView.class,
                () -> {
                    ProductView created = createProductUseCase.execute(actorId, command);
                    return ResponseEntity
                            .status(HttpStatus.CREATED)
                            .body(ApiResponse.created(
                                    "Producto creado exitosamente",
                                    request.getRequestURI(),
                                    created
                            ));
                }
        );
    }

    /**
     * Partially edits a seller-owned product while enforcing BOLA ownership and optimistic locking.
     *
     * @param id      product public UUID.
     * @param body    validated partial update payload.
     * @param request HTTP servlet request.
     * @return HTTP 200 OK wrapping updated {@link ProductView}.
     */
    @PatchMapping("/products/{id}")
    @Operation(
            summary = "Editar producto propio (PROVEEDOR + Dueño)",
            description = "Actualiza parcialmente los campos del producto. Valida ownership (BOLA) y concurrencia optimista (@Version).",
            parameters = {
                    @Parameter(
                            name = "X-Dev-User-Id",
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Cabecera temporal de desarrollo (dev)",
                            example = "11111111-1111-4111-8111-111111111101"
                    )
            }
    )
    public ResponseEntity<ApiResponse<ProductView>> updateProduct(
            @Parameter(description = "UUID del producto", example = "22222222-2222-4222-8222-222222222201")
            @PathVariable UUID id,
            @Valid @RequestBody UpdateProductRequest body,
            HttpServletRequest request
    ) {
        UUID actorId = currentUserProvider.getCurrentUserId();
        ProductView updated = updateProductUseCase.updateDetails(actorId, id, body.toCommand());
        return ResponseEntity.ok(ApiResponse.ok(
                "Producto actualizado exitosamente",
                request.getRequestURI(),
                updated
        ));
    }

    /**
     * Replaces the image of a seller-owned product after verifying ownership and Magic Bytes.
     *
     * @param id      product public UUID.
     * @param file    replacement product photo (JPEG, PNG, or WebP, max 5 MB).
     * @param request HTTP servlet request.
     * @return HTTP 200 OK wrapping updated {@link ProductView}.
     */
    @PutMapping(value = "/products/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Reemplazar imagen del producto (PROVEEDOR + Dueño)",
            description = "Valida ownership (BOLA) y Magic Bytes binarios antes de subir la nueva imagen.",
            parameters = {
                    @Parameter(
                            name = "X-Dev-User-Id",
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Cabecera temporal de desarrollo (dev)",
                            example = "11111111-1111-4111-8111-111111111101"
                    )
            }
    )
    public ResponseEntity<ApiResponse<ProductView>> updateProductImage(
            @Parameter(description = "UUID del producto", example = "22222222-2222-4222-8222-222222222201")
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request
    ) {
        UUID actorId = currentUserProvider.getCurrentUserId();
        ImageUploadRequest imageRequest = toImageUploadRequest(file);
        ProductView updated = updateProductUseCase.updateImage(actorId, id, imageRequest);
        return ResponseEntity.ok(ApiResponse.ok(
                "Imagen del producto actualizada exitosamente",
                request.getRequestURI(),
                updated
        ));
    }

    /**
     * Soft-deletes a seller-owned product ({@code deleted_at = NOW()}).
     *
     * @param id      product public UUID.
     * @param request HTTP servlet request.
     * @return HTTP 200 OK standardized confirmation response.
     */
    @DeleteMapping("/products/{id}")
    @Operation(
            summary = "Eliminar producto propio (Soft Delete)",
            description = "Aplica borrado lógico (deleted_at) al producto tras validar ownership (BOLA).",
            parameters = {
                    @Parameter(
                            name = "X-Dev-User-Id",
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Cabecera temporal de desarrollo (dev)",
                            example = "11111111-1111-4111-8111-111111111101"
                    )
            }
    )
    public ResponseEntity<ApiResponse<Object>> deleteProduct(
            @Parameter(description = "UUID del producto", example = "22222222-2222-4222-8222-222222222201")
            @PathVariable UUID id,
            HttpServletRequest request
    ) {
        UUID actorId = currentUserProvider.getCurrentUserId();
        deleteProductUseCase.execute(actorId, id);
        return ResponseEntity.ok(ApiResponse.ok(
                "Producto eliminado exitosamente",
                request.getRequestURI(),
                Collections.emptyList()
        ));
    }

    /**
     * Atomically purchases an available product ({@code DISPONIBLE -> AGOTADO}) using a
     * PostgreSQL {@code SELECT ... FOR UPDATE} row lock and optional Stripe-style
     * {@code Idempotency-Key} protection. Prevents self-purchases and concurrent double-buying.
     *
     * @param id             product public UUID.
     * @param idempotencyKey optional {@code Idempotency-Key} header preventing double purchases on retry.
     * @param request        HTTP servlet request.
     * @return HTTP 200 OK wrapping the purchased {@link ProductView}.
     */
    @PostMapping("/products/{id}/purchase")
    @Operation(
            summary = "Comprar producto atómicamente (P2P)",
            description = "Bloquea la fila del producto con SELECT ... FOR UPDATE para ejecutar de forma atómica "
                    + "DISPONIBLE -> AGOTADO, impidiendo autocompra y doble compra concurrente. Soporta Idempotency-Key.",
            parameters = {
                    @Parameter(
                            name = "X-Dev-User-Id",
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Cabecera temporal de desarrollo (dev) — usa un UUID distinto al vendedor del producto",
                            example = "11111111-1111-4111-8111-111111111102"
                    ),
                    @Parameter(
                            name = IdempotencyService.IDEMPOTENCY_KEY_HEADER,
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Clave única de idempotencia (estilo Stripe) para reintentos seguros"
                    )
            }
    )
    public ResponseEntity<ApiResponse<ProductView>> purchaseProduct(
            @Parameter(description = "UUID del producto a comprar", example = "22222222-2222-4222-8222-222222222201")
            @PathVariable UUID id,
            @RequestHeader(value = IdempotencyService.IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            HttpServletRequest request
    ) {
        UUID buyerId = currentUserProvider.getCurrentUserId();
        String endpoint = "POST /api/v1/products/" + id + "/purchase";
        String canonicalPayload = "purchase:" + id + ":buyer:" + buyerId;

        return idempotencyService.execute(
                idempotencyKey,
                buyerId,
                endpoint,
                canonicalPayload,
                ProductView.class,
                () -> {
                    ProductView purchased = purchaseProductUseCase.execute(buyerId, id);
                    return ResponseEntity.ok(ApiResponse.ok(
                            "Producto comprado exitosamente",
                            request.getRequestURI(),
                            purchased
                    ));
                }
        );
    }

    /**
     * Adapts a Spring {@link MultipartFile} into an immutable domain {@link ImageUploadRequest}.
     *
     * @param file uploaded multipart file.
     * @return immutable binary image upload request tagged as {@link ImageCategory#PRODUCT}.
     */
    private ImageUploadRequest toImageUploadRequest(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("La imagen del producto es obligatoria y no puede estar vacía");
        }
        try {
            return new ImageUploadRequest(
                    file.getOriginalFilename(),
                    file.getContentType(),
                    file.getBytes(),
                    ImageCategory.PRODUCT
            );
        } catch (IOException ex) {
            throw new BadRequestException("No se pudo leer el archivo de imagen enviado");
        }
    }

    /**
     * Builds a deterministic fingerprint of product creation fields + image size/name so reusing
     * an {@code Idempotency-Key} with modified product fields is detected as a 409 Conflict.
     *
     * @param cmd creation command.
     * @return canonical fingerprint string hashed with SHA-256 by {@link IdempotencyService}.
     */
    private String buildCreateProductFingerprint(CreateProductCommand cmd) {
        return String.join("|",
                cmd.name() == null ? "" : cmd.name().trim(),
                cmd.description() == null ? "" : cmd.description().trim(),
                cmd.price() == null ? "" : cmd.price().stripTrailingZeros().toPlainString(),
                cmd.location() == null ? "" : cmd.location().trim(),
                cmd.category() == null ? "" : cmd.category().name(),
                cmd.availability() == null ? ProductAvailability.DISPONIBLE.name() : cmd.availability().name(),
                String.valueOf(cmd.image().sizeInBytes()),
                IdempotencyService.sha256Hex(cmd.image().content())
        );
    }
}
