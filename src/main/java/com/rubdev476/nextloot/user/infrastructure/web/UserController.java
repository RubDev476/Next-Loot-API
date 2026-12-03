package com.rubdev476.nextloot.user.infrastructure.web;

import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.CurrentUserProvider;
import com.rubdev476.nextloot.shared.domain.ImageCategory;
import com.rubdev476.nextloot.shared.domain.ImageUploadRequest;
import com.rubdev476.nextloot.shared.infrastructure.web.ApiResponse;
import com.rubdev476.nextloot.user.application.GetUserProfileUseCase;
import com.rubdev476.nextloot.user.application.OwnUserProfileView;
import com.rubdev476.nextloot.user.application.PublicUserProfileView;
import com.rubdev476.nextloot.user.application.UpdateAvatarUseCase;
import com.rubdev476.nextloot.user.application.UpdateOwnProfileUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * Inbound REST Adapter (Hexagonal Architecture) exposing the {@code /api/v1/users} endpoints.
 * Delegates all business logic to application use cases and resolves the authenticated actor
 * strictly through {@link CurrentUserProvider} rather than trusting client-supplied IDs.
 */
@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users", description = "Perfiles públicos de vendedores, onboarding y gestión del perfil propio")
public class UserController {

    private final GetUserProfileUseCase getUserProfileUseCase;
    private final UpdateOwnProfileUseCase updateOwnProfileUseCase;
    private final UpdateAvatarUseCase updateAvatarUseCase;
    private final CurrentUserProvider currentUserProvider;

    /**
     * Creates the REST controller with constructor-injected application use cases and actor resolver.
     *
     * @param getUserProfileUseCase   use case for public and private profile queries.
     * @param updateOwnProfileUseCase use case for self-service profile and onboarding updates.
     * @param updateAvatarUseCase     use case for custom avatar uploads.
     * @param currentUserProvider     outbound port resolving the currently authenticated user ID.
     */
    public UserController(
            GetUserProfileUseCase getUserProfileUseCase,
            UpdateOwnProfileUseCase updateOwnProfileUseCase,
            UpdateAvatarUseCase updateAvatarUseCase,
            CurrentUserProvider currentUserProvider
    ) {
        this.getUserProfileUseCase = getUserProfileUseCase;
        this.updateOwnProfileUseCase = updateOwnProfileUseCase;
        this.updateAvatarUseCase = updateAvatarUseCase;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * Returns the public profile of any active marketplace seller along with their active product count.
     *
     * @param id      seller public UUID.
     * @param request HTTP servlet request for response path metadata.
     * @return standardized {@link ApiResponse} wrapping {@link PublicUserProfileView}.
     */
    @GetMapping("/{id}")
    @Operation(
            summary = "Obtener perfil público de un usuario",
            description = "Devuelve los datos públicos del vendedor junto con el conteo de productos activos."
    )
    public ResponseEntity<ApiResponse<PublicUserProfileView>> getPublicProfile(
            @Parameter(description = "UUID del vendedor", example = "11111111-1111-4111-8111-111111111101")
            @PathVariable UUID id,
            HttpServletRequest request
    ) {
        PublicUserProfileView profile = getUserProfileUseCase.getPublicProfile(id);
        return ResponseEntity.ok(ApiResponse.ok(
                "Perfil de usuario obtenido exitosamente",
                request.getRequestURI(),
                profile
        ));
    }

    /**
     * Returns the full private profile and onboarding state ({@code profileCompleted}, {@code roles})
     * of the currently authenticated user.
     *
     * @param request HTTP servlet request for response path metadata.
     * @return standardized {@link ApiResponse} wrapping {@link OwnUserProfileView}.
     */
    @GetMapping("/me")
    @Operation(
            summary = "Obtener mi perfil actual",
            description = "Devuelve los datos completos de sesión del usuario autenticado (incluyendo profileCompleted y roles). "
                    + "En desarrollo previo al Paso 4 puedes enviar la cabecera opcional X-Dev-User-Id.",
            parameters = {
                    @Parameter(
                            name = "X-Dev-User-Id",
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Cabecera temporal de desarrollo (dev) para elegir un usuario sembrado; por defecto usa Nexus Tech Hardware",
                            example = "11111111-1111-4111-8111-111111111101"
                    )
            }
    )
    public ResponseEntity<ApiResponse<OwnUserProfileView>> getOwnProfile(HttpServletRequest request) {
        UUID currentUserId = currentUserProvider.getCurrentUserId();
        OwnUserProfileView profile = getUserProfileUseCase.getOwnProfile(currentUserId);
        return ResponseEntity.ok(ApiResponse.ok(
                "Perfil propio obtenido exitosamente",
                request.getRequestURI(),
                profile
        ));
    }

    /**
     * Updates the authenticated user's profile and completes post-OAuth onboarding
     * (name, phone, userType, and self-assignable roles {@code ROLE_CLIENTE}/{@code ROLE_PROVEEDOR}).
     *
     * @param body    validated profile update request.
     * @param request HTTP servlet request for response path metadata.
     * @return standardized {@link ApiResponse} wrapping updated {@link OwnUserProfileView}.
     */
    @PatchMapping("/me")
    @Operation(
            summary = "Actualizar mi perfil / completar onboarding",
            description = "Permite editar nombre, teléfono, tipo de usuario (PARTICULAR/EMPRESA) y, para cuentas EMPRESA, "
                    + "la información comercial (businessProfile). Marca profileCompleted en true.",
            parameters = {
                    @Parameter(
                            name = "X-Dev-User-Id",
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Cabecera temporal de desarrollo (dev) para elegir un usuario sembrado",
                            example = "11111111-1111-4111-8111-111111111101"
                    )
            }
    )
    public ResponseEntity<ApiResponse<OwnUserProfileView>> updateOwnProfile(
            @Valid @RequestBody UpdateOwnProfileRequest body,
            HttpServletRequest request
    ) {
        UUID currentUserId = currentUserProvider.getCurrentUserId();
        OwnUserProfileView updated = updateOwnProfileUseCase.execute(currentUserId, body.toCommand());
        return ResponseEntity.ok(ApiResponse.ok(
                "Perfil actualizado exitosamente",
                request.getRequestURI(),
                updated
        ));
    }

    /**
     * Uploads and validates a new custom avatar image (binary Magic Bytes + 5 MB max) for the
     * currently authenticated user using Cloudinary or the Unsplash fallback strategy.
     *
     * @param file    multipart image file (JPEG, PNG, or WebP).
     * @param request HTTP servlet request for response path metadata.
     * @return standardized {@link ApiResponse} wrapping updated {@link OwnUserProfileView}.
     */
    @PutMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Actualizar foto de perfil",
            description = "Sube una nueva foto de perfil validando los Magic Bytes reales (JPEG, PNG o WebP, máx. 5 MB). "
                    + "Usa Cloudinary si hay credenciales o el fallback de Unsplash en desarrollo.",
            parameters = {
                    @Parameter(
                            name = "X-Dev-User-Id",
                            in = ParameterIn.HEADER,
                            required = false,
                            description = "Cabecera temporal de desarrollo (dev) para elegir un usuario sembrado",
                            example = "11111111-1111-4111-8111-111111111101"
                    )
            }
    )
    public ResponseEntity<ApiResponse<OwnUserProfileView>> updateAvatar(
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request
    ) {
        UUID currentUserId = currentUserProvider.getCurrentUserId();
        ImageUploadRequest imageRequest = toImageUploadRequest(file);
        OwnUserProfileView updated = updateAvatarUseCase.execute(currentUserId, imageRequest);
        return ResponseEntity.ok(ApiResponse.ok(
                "Foto de perfil actualizada exitosamente",
                request.getRequestURI(),
                updated
        ));
    }

    /**
     * Adapts Spring's {@link MultipartFile} into a pure domain {@link ImageUploadRequest}.
     *
     * @param file uploaded multipart file.
     * @return immutable binary image upload request.
     */
    private ImageUploadRequest toImageUploadRequest(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("El archivo de imagen es obligatorio y no puede estar vacío");
        }
        try {
            return new ImageUploadRequest(
                    file.getOriginalFilename(),
                    file.getContentType(),
                    file.getBytes(),
                    ImageCategory.AVATAR
            );
        } catch (IOException ex) {
            throw new BadRequestException("No se pudo leer el archivo de imagen enviado");
        }
    }
}
