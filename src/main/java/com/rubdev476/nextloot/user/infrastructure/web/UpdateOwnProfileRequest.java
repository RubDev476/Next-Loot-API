package com.rubdev476.nextloot.user.infrastructure.web;

import com.rubdev476.nextloot.user.application.UpdateOwnProfileCommand;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.UserType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * Immutable REST request DTO (Java {@code record}) for {@code PATCH /api/v1/users/me}.
 * Only exposes fields safe for self-service editing or post-OAuth onboarding (OWASP API3 —
 * prevents Mass Assignment of {@code verified}, {@code enabled}, {@code email}, or OAuth identity).
 *
 * @param name     optional display name (1 to 100 characters).
 * @param phone    optional contact phone number (digits, spaces, +, -, parentheses; max 20 chars).
 * @param userType optional account type ({@code PARTICULAR} or {@code EMPRESA}).
 * @param roles    optional self-assignable roles ({@code ROLE_CLIENTE} and/or {@code ROLE_PROVEEDOR}).
 */
@Schema(description = "Datos editables del perfil propio u onboarding post-OAuth")
public record UpdateOwnProfileRequest(
        @Schema(description = "Nombre público del usuario o tienda", example = "Alejandro PC Builder")
        @Size(min = 2, max = 100, message = "El nombre debe tener entre 2 y 100 caracteres")
        String name,

        @Schema(description = "Teléfono de contacto (opcional)", example = "+52 33 1290 4455")
        @Size(max = 20, message = "El teléfono no puede exceder los 20 caracteres")
        @Pattern(
                regexp = "^$|^[0-9+\\-\\s()]+$",
                message = "El teléfono solo puede contener números, espacios y los símbolos +, -, (, )"
        )
        String phone,

        @Schema(description = "Tipo de cuenta: PARTICULAR o EMPRESA", example = "PARTICULAR")
        UserType userType,

        @Schema(description = "Roles solicitados (solo ROLE_CLIENTE y/o ROLE_PROVEEDOR)", example = "[\"ROLE_CLIENTE\", \"ROLE_PROVEEDOR\"]")
        Set<Role> roles
) {

    /**
     * Converts this web request DTO into a framework-independent application command.
     *
     * @return immutable {@link UpdateOwnProfileCommand}.
     */
    public UpdateOwnProfileCommand toCommand() {
        return new UpdateOwnProfileCommand(name, phone, userType, roles);
    }
}
