package com.rubdev476.nextloot.auth.infrastructure.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Immutable request DTO (Java {@code record}) for the development-only
 * {@code POST /api/v1/auth/dev-login} endpoint ({@code @Profile("dev")}).
 *
 * @param email email of an existing seeded user or a brand-new simulated OAuth user.
 * @param name  optional display name used only when auto-provisioning a new simulated dev user.
 */
@Schema(description = "Solicitud de inicio de sesión local exclusivo del perfil dev")
public record DevLoginRequest(
        @Schema(
                description = "Correo de un usuario sembrado (ej. contacto@nexustech.io, alex.modder@gmail.com) "
                        + "o un correo nuevo para simular primer login OAuth con onboarding",
                example = "contacto@nexustech.io"
        )
        @NotBlank(message = "El correo electrónico es obligatorio")
        @Email(message = "El formato del correo electrónico no es válido")
        @Size(max = 160, message = "El correo electrónico no puede exceder los 160 caracteres")
        String email,

        @Schema(
                description = "Nombre opcional si el correo no existe aún y se simula un registro nuevo",
                example = "Nuevo Gamer Dev"
        )
        @Size(max = 100, message = "El nombre no puede exceder los 100 caracteres")
        String name
) {
}
