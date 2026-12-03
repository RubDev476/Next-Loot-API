package com.rubdev476.nextloot.product.infrastructure.web;

import com.rubdev476.nextloot.product.application.UpdateProductCommand;
import com.rubdev476.nextloot.product.domain.ProductAvailability;
import com.rubdev476.nextloot.product.domain.ProductCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Immutable REST request DTO (Java {@code record}) for {@code PATCH /api/v1/products/{id}}.
 * Strictly excludes {@code sellerId}, {@code buyerId}, and {@code deletedAt} to prevent
 * OWASP API3 Mass Assignment. Supports optional {@code expectedVersion} for optimistic locking.
 *
 * @param name            optional updated product title.
 * @param description     optional updated description.
 * @param price           optional updated positive USD price.
 * @param location        optional updated location.
 * @param category        optional updated category.
 * @param availability    optional updated availability state.
 * @param expectedVersion optional version last read by the client for concurrency check.
 */
@Schema(description = "Campos editables de una publicación de producto")
public record UpdateProductRequest(
        @Schema(description = "Título actualizado del producto", example = "NVIDIA RTX 4070 Ti Super 16GB ASUS TUF")
        @Size(min = 3, max = 140, message = "El nombre debe tener entre 3 y 140 caracteres")
        String name,

        @Schema(description = "Descripción actualizada y estado del hardware")
        @Size(min = 10, max = 4000, message = "La descripción debe tener entre 10 y 4000 caracteres")
        String description,

        @Schema(description = "Precio actualizado en USD", example = "719.99")
        @DecimalMin(value = "0.01", message = "El precio debe ser mayor a 0")
        @DecimalMax(value = "9999999999.99", message = "El precio excede el límite permitido")
        BigDecimal price,

        @Schema(description = "Ubicación actualizada", example = "Ciudad de México, Benito Juárez")
        @Size(min = 2, max = 120, message = "La ubicación debe tener entre 2 y 120 caracteres")
        String location,

        @Schema(description = "Categoría de hardware")
        ProductCategory category,

        @Schema(description = "Disponibilidad: DISPONIBLE, AGOTADO o PROXIMAMENTE")
        ProductAvailability availability,

        @Schema(description = "Versión optimista opcional para detectar ediciones concurrentes (409 Conflict)", example = "0")
        Long expectedVersion
) {

    /**
     * Maps this validated web DTO into a framework-independent application command.
     *
     * @return immutable {@link UpdateProductCommand}.
     */
    public UpdateProductCommand toCommand() {
        return new UpdateProductCommand(name, description, price, location, category, availability, expectedVersion);
    }
}
