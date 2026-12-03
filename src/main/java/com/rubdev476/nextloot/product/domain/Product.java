package com.rubdev476.nextloot.product.domain;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.ConflictException;
import com.rubdev476.nextloot.shared.domain.ForbiddenOperationException;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Rich Domain Aggregate Root representing a peer-to-peer Hardware &amp; Gaming listing
 * in pure Java (zero Spring or JPA imports — Hexagonal Architecture + Tactical DDD).
 * Enforces ownership checks ({@link #assertOwnedBy(UUID)} against OWASP API1 BOLA/IDOR),
 * atomic purchase transitions ({@link #markPurchased(UUID)}), optimistic locking version checks,
 * and Soft Delete ({@link #markDeleted(UUID)}).
 */
public class Product {

    private static final int MAX_NAME_LENGTH = 140;
    private static final int MAX_LOCATION_LENGTH = 120;
    private static final int MAX_IMAGE_URL_LENGTH = 500;

    private final UUID id;
    private final UUID sellerId;
    private final Instant createdAt;
    private final long version;

    private UUID buyerId;
    private String name;
    private String description;
    private Money price;
    private String location;
    private String imageUrl;
    private ProductCategory category;
    private ProductAvailability availability;
    private Instant deletedAt;
    private Instant updatedAt;

    private Product(
            UUID id,
            UUID sellerId,
            UUID buyerId,
            String name,
            String description,
            Money price,
            String location,
            String imageUrl,
            ProductCategory category,
            ProductAvailability availability,
            long version,
            Instant deletedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.sellerId = Objects.requireNonNull(sellerId, "sellerId must not be null");
        this.buyerId = buyerId;
        this.name = requireValidText(name, MAX_NAME_LENGTH, "El nombre del producto debe tener entre 1 y 140 caracteres");
        this.description = requireNonBlank(description, "La descripción del producto es obligatoria");
        this.price = Objects.requireNonNull(price, "price must not be null");
        this.location = requireValidText(location, MAX_LOCATION_LENGTH, "La ubicación debe tener entre 1 y 120 caracteres");
        this.imageUrl = requireValidText(imageUrl, MAX_IMAGE_URL_LENGTH, "La URL de imagen del producto no es válida");
        this.category = Objects.requireNonNull(category, "category must not be null");
        this.availability = availability == null ? ProductAvailability.DISPONIBLE : availability;
        this.version = version;
        this.deletedAt = deletedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    /**
     * Static Factory Method publishing a brand-new marketplace product listing.
     *
     * @param sellerId     UUID of the authenticated {@code ROLE_PROVEEDOR} seller.
     * @param name         listing title.
     * @param description  hardware condition and specifications.
     * @param price        validated positive {@link Money} price.
     * @param location     pickup/shipping location.
     * @param imageUrl     validated HTTPS image URL from {@code ImageStoragePort}.
     * @param category     hardware category.
     * @param availability initial availability (defaults to {@link ProductAvailability#DISPONIBLE}).
     * @return newly created {@link Product} aggregate.
     */
    public static Product create(
            UUID sellerId,
            String name,
            String description,
            Money price,
            String location,
            String imageUrl,
            ProductCategory category,
            ProductAvailability availability
    ) {
        return createWithId(
                UUID.randomUUID(),
                sellerId,
                name,
                description,
                price,
                location,
                imageUrl,
                category,
                availability
        );
    }

    /**
     * Static Factory Method publishing a new listing with a pre-generated UUID (used when
     * cloud storage requires the product ID upfront to bind a deterministic {@code public_id}).
     *
     * @param id           pre-generated product UUID.
     * @param sellerId     UUID of the authenticated seller.
     * @param name         listing title.
     * @param description  hardware condition and specifications.
     * @param price        validated positive {@link Money} price.
     * @param location     pickup/shipping location.
     * @param imageUrl     validated HTTPS image URL from {@code ImageStoragePort}.
     * @param category     hardware category.
     * @param availability initial availability (defaults to {@link ProductAvailability#DISPONIBLE}).
     * @return newly created {@link Product} aggregate.
     */
    public static Product createWithId(
            UUID id,
            UUID sellerId,
            String name,
            String description,
            Money price,
            String location,
            String imageUrl,
            ProductCategory category,
            ProductAvailability availability
    ) {
        if (category == null) {
            throw new BadRequestException("La categoría del producto es obligatoria");
        }
        Instant now = Instant.now();
        return new Product(
                id,
                sellerId,
                null,
                name,
                description,
                price,
                location,
                imageUrl,
                category,
                availability == null ? ProductAvailability.DISPONIBLE : availability,
                0L,
                null,
                now,
                now
        );
    }

    /**
     * Static Factory Method reconstituting a persisted {@link Product} aggregate.
     *
     * @param id           product UUID.
     * @param sellerId     owner seller UUID.
     * @param buyerId      buyer UUID (null if unsold).
     * @param name         product title.
     * @param description  product description.
     * @param price        product price VO.
     * @param location     seller location.
     * @param imageUrl     product image HTTPS URL.
     * @param category     product category.
     * @param availability current availability status.
     * @param version      optimistic locking version number.
     * @param deletedAt    soft-delete timestamp (null if active).
     * @param createdAt    creation timestamp.
     * @param updatedAt    last update timestamp.
     * @return reconstituted {@link Product} aggregate.
     */
    public static Product reconstitute(
            UUID id,
            UUID sellerId,
            UUID buyerId,
            String name,
            String description,
            Money price,
            String location,
            String imageUrl,
            ProductCategory category,
            ProductAvailability availability,
            long version,
            Instant deletedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new Product(
                id,
                sellerId,
                buyerId,
                name,
                description,
                price,
                location,
                imageUrl,
                category,
                availability,
                version,
                deletedAt,
                createdAt,
                updatedAt
        );
    }

    /**
     * OWASP API1 (BOLA/IDOR) domain guard verifying that the acting user owns this product.
     *
     * @param actorId UUID of the authenticated user derived exclusively from the security context.
     * @throws ForbiddenOperationException if {@code actorId} does not match {@link #sellerId}.
     */
    public void assertOwnedBy(UUID actorId) {
        if (actorId == null || !this.sellerId.equals(actorId)) {
            throw new ForbiddenOperationException("No tienes permiso para modificar este producto");
        }
    }

    /**
     * Ensures the product has not been soft-deleted.
     *
     * @throws ResourceNotFoundException if {@link #deletedAt} is non-null.
     */
    public void assertNotDeleted() {
        if (this.deletedAt != null) {
            throw new ResourceNotFoundException("Producto no encontrado");
        }
    }

    /**
     * Applies partial edits to an active product after verifying ownership and optional
     * optimistic-lock version consistency. Prevents reopening a product already purchased
     * by a buyer.
     *
     * @param actorId         authenticated seller UUID.
     * @param expectedVersion optional client-supplied version for optimistic locking check.
     * @param newName         optional new title.
     * @param newDescription  optional new description.
     * @param newPrice        optional new price VO.
     * @param newLocation     optional new location.
     * @param newCategory     optional new category.
     * @param newAvailability optional new availability.
     */
    public void updateDetails(
            UUID actorId,
            Long expectedVersion,
            String newName,
            String newDescription,
            Money newPrice,
            String newLocation,
            ProductCategory newCategory,
            ProductAvailability newAvailability
    ) {
        assertNotDeleted();
        assertOwnedBy(actorId);

        if (expectedVersion != null && expectedVersion != this.version) {
            throw new ConflictException(
                    "El producto fue modificado por otra operación concurrente. Recarga e intenta de nuevo"
            );
        }

        if (this.buyerId != null) {
            throw new ConflictException("No se puede editar un producto que ya fue comprado");
        }

        if (newName != null) {
            this.name = requireValidText(newName, MAX_NAME_LENGTH, "El nombre del producto debe tener entre 1 y 140 caracteres");
        }
        if (newDescription != null) {
            this.description = requireNonBlank(newDescription, "La descripción del producto no puede estar vacía");
        }
        if (newPrice != null) {
            this.price = newPrice;
        }
        if (newLocation != null) {
            this.location = requireValidText(newLocation, MAX_LOCATION_LENGTH, "La ubicación debe tener entre 1 y 120 caracteres");
        }
        if (newCategory != null) {
            this.category = newCategory;
        }
        if (newAvailability != null) {
            this.availability = newAvailability;
        }

        this.updatedAt = Instant.now();
    }

    /**
     * Replaces the product's image URL after verifying active state and seller ownership.
     *
     * @param actorId     authenticated seller UUID.
     * @param newImageUrl validated HTTPS URL returned by {@code ImageStoragePort}.
     */
    public void updateImage(UUID actorId, String newImageUrl) {
        assertNotDeleted();
        assertOwnedBy(actorId);
        if (this.buyerId != null) {
            throw new ConflictException("No se puede cambiar la imagen de un producto que ya fue comprado");
        }
        this.imageUrl = requireValidText(newImageUrl, MAX_IMAGE_URL_LENGTH, "La URL de imagen del producto no es válida");
        this.updatedAt = Instant.now();
    }

    /**
     * Marks the product as soft-deleted ({@code deleted_at = NOW()}) after verifying ownership.
     * Preserves historical data and foreign-key integrity.
     *
     * @param actorId authenticated seller UUID.
     */
    public void markDeleted(UUID actorId) {
        assertNotDeleted();
        assertOwnedBy(actorId);
        Instant now = Instant.now();
        this.deletedAt = now;
        this.updatedAt = now;
    }

    /**
     * Executes the atomic peer-to-peer purchase transition ({@code DISPONIBLE -> AGOTADO}).
     * Intended to run inside a transaction holding a {@code PESSIMISTIC_WRITE} row lock.
     * Prevents self-purchases and double-purchases cleanly with {@link ConflictException}.
     *
     * @param buyerId UUID of the authenticated buyer.
     */
    public void markPurchased(UUID buyerId) {
        assertNotDeleted();
        if (buyerId == null) {
            throw new BadRequestException("El comprador es obligatorio");
        }
        if (this.sellerId.equals(buyerId)) {
            throw new ConflictException("No puedes comprar tu propio producto");
        }
        if (this.availability != ProductAvailability.DISPONIBLE || this.buyerId != null) {
            throw new ConflictException("El producto ya no está disponible para compra");
        }

        this.buyerId = buyerId;
        this.availability = ProductAvailability.AGOTADO;
        this.updatedAt = Instant.now();
    }

    private static String requireValidText(String value, int maxLength, String errorMessage) {
        if (value == null) {
            throw new BadRequestException(errorMessage);
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw new BadRequestException(errorMessage);
        }
        return trimmed;
    }

    private static String requireNonBlank(String value, String errorMessage) {
        if (value == null || value.trim().isEmpty()) {
            throw new BadRequestException(errorMessage);
        }
        return value.trim();
    }

    public UUID getId() {
        return id;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Money getPrice() {
        return price;
    }

    public String getLocation() {
        return location;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public ProductCategory getCategory() {
        return category;
    }

    public ProductAvailability getAvailability() {
        return availability;
    }

    public long getVersion() {
        return version;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
