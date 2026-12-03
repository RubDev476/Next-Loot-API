package com.rubdev476.nextloot.user.infrastructure.web;

import com.rubdev476.nextloot.user.domain.BusinessProfile;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Immutable nested REST DTO (Java {@code record}) carrying storefront information for
 * {@code EMPRESA} accounts inside {@link UpdateOwnProfileRequest}.
 *
 * @param description   required store description / warranty info (max 300 chars).
 * @param address       required physical store or pickup address (max 180 chars).
 * @param businessHours optional store hours (max 120 chars).
 * @param websiteUrl    optional official store website ({@code http://} or {@code https://}, max 255 chars).
 */
@Schema(description = "Información comercial de escaparate (obligatoria para cuentas tipo EMPRESA, no permitida en PARTICULAR)")
public record BusinessProfileRequest(
        @Schema(
                description = "Especialidad de la tienda y políticas de garantía",
                example = "Tienda especializada en GPUs y ensambles custom con garantía de 6 meses"
        )
        @NotBlank(message = "La descripción de la empresa es obligatoria")
        @Size(max = 300, message = "La descripción de la empresa no puede exceder los 300 caracteres")
        String description,

        @Schema(
                description = "Dirección física o sucursal de entrega/pruebas",
                example = "Av. Insurgentes Sur 1450, Local 4, Benito Juárez, CDMX"
        )
        @NotBlank(message = "La dirección de la empresa es obligatoria")
        @Size(max = 180, message = "La dirección de la empresa no puede exceder los 180 caracteres")
        String address,

        @Schema(description = "Horario de atención (opcional)", example = "Lun-Sáb 10:00 a 20:00")
        @Size(max = 120, message = "El horario de atención no puede exceder los 120 caracteres")
        String businessHours,

        @Schema(description = "Sitio web oficial http:// o https:// (opcional)", example = "https://nexustech.io")
        @Size(max = 255, message = "La URL del sitio web no puede exceder los 255 caracteres")
        String websiteUrl
) {

    /**
     * Converts this validated request DTO into a pure domain {@link BusinessProfile} Value Object.
     *
     * @return immutable {@link BusinessProfile}.
     */
    public BusinessProfile toDomain() {
        return new BusinessProfile(description, address, businessHours, websiteUrl);
    }
}
