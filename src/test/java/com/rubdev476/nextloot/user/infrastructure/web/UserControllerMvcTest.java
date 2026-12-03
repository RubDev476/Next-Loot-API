package com.rubdev476.nextloot.user.infrastructure.web;

import com.rubdev476.nextloot.auth.infrastructure.jwt.JwtAuthenticationFilter;
import com.rubdev476.nextloot.shared.domain.BadRequestException;
import com.rubdev476.nextloot.shared.domain.CurrentUserProvider;
import com.rubdev476.nextloot.shared.domain.ResourceNotFoundException;
import com.rubdev476.nextloot.shared.infrastructure.security.RateLimitFilter;
import com.rubdev476.nextloot.shared.infrastructure.web.GlobalExceptionHandler;
import com.rubdev476.nextloot.user.application.BusinessProfileView;
import com.rubdev476.nextloot.user.application.GetUserProfileUseCase;
import com.rubdev476.nextloot.user.application.OwnUserProfileView;
import com.rubdev476.nextloot.user.application.PublicUserProfileView;
import com.rubdev476.nextloot.user.application.UpdateAvatarUseCase;
import com.rubdev476.nextloot.user.application.UpdateOwnProfileUseCase;
import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.UserType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = UserController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {JwtAuthenticationFilter.class, RateLimitFilter.class}
        )
)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class UserControllerMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GetUserProfileUseCase getUserProfileUseCase;

    @MockitoBean
    private UpdateOwnProfileUseCase updateOwnProfileUseCase;

    @MockitoBean
    private UpdateAvatarUseCase updateAvatarUseCase;

    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    @Test
    void getPublicProfile_returns200WithBusinessProfile_whenEmpresaExists() throws Exception {
        UUID sellerId = UUID.fromString("11111111-1111-4111-8111-111111111101");
        PublicUserProfileView view = new PublicUserProfileView(
                sellerId,
                "Nexus Tech Hardware",
                "contacto@nexustech.io",
                "+52 55 4912 8841",
                "https://images.unsplash.com/avatar.jpg",
                UserType.EMPRESA,
                new BusinessProfileView("Tienda GPUs", "CDMX", "Lun-Sáb 10-20", "https://nexustech.io"),
                true,
                List.of(Role.ROLE_USER),
                3L,
                Instant.now()
        );
        when(getUserProfileUseCase.getPublicProfile(sellerId)).thenReturn(view);

        mockMvc.perform(get("/api/v1/users/{id}", sellerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data.name").value("Nexus Tech Hardware"))
                .andExpect(jsonPath("$.data.businessProfile.websiteUrl").value("https://nexustech.io"))
                .andExpect(jsonPath("$.data.activeProductsCount").value(3));
    }

    @Test
    void getPublicProfile_returns404_whenUserNotFound() throws Exception {
        UUID missingId = UUID.randomUUID();
        when(getUserProfileUseCase.getPublicProfile(missingId))
                .thenThrow(new ResourceNotFoundException("Usuario no encontrado"));

        mockMvc.perform(get("/api/v1/users/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.message").value("Usuario no encontrado"));
    }

    @Test
    void updateOwnProfile_returns400_whenEmpresaMissingBusinessProfile() throws Exception {
        UUID userId = UUID.fromString("11111111-1111-4111-8111-111111111102");
        when(currentUserProvider.getCurrentUserId()).thenReturn(userId);
        when(updateOwnProfileUseCase.execute(eq(userId), any()))
                .thenThrow(new BadRequestException(
                        "Las cuentas tipo EMPRESA deben incluir información comercial (descripción y dirección)"
                ));

        mockMvc.perform(patch("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userType": "EMPRESA"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void updateOwnProfile_returns400_whenPhoneFormatInvalid() throws Exception {
        mockMvc.perform(patch("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phone": "abc-not-a-phone!"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.data.phone").exists());
    }

    @Test
    void updateAvatar_returns200_whenValidPngUploaded() throws Exception {
        UUID userId = UUID.fromString("11111111-1111-4111-8111-111111111101");
        when(currentUserProvider.getCurrentUserId()).thenReturn(userId);
        OwnUserProfileView updated = new OwnUserProfileView(
                userId,
                AuthProvider.GOOGLE,
                "Nexus Tech Hardware",
                "contacto@nexustech.io",
                "+52 55 4912 8841",
                "https://images.unsplash.com/new-avatar",
                true,
                UserType.EMPRESA,
                new BusinessProfileView("Tienda GPUs", "CDMX", "Lun-Sáb", "https://nexustech.io"),
                true,
                true,
                true,
                List.of(Role.ROLE_USER),
                Instant.now(),
                Instant.now()
        );
        when(updateAvatarUseCase.execute(eq(userId), any())).thenReturn(updated);

        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", pngBytes);

        mockMvc.perform(multipart("/api/v1/users/me/avatar")
                        .file(file)
                        .with(req -> {
                            req.setMethod("PUT");
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.data.avatarCustomized").value(true))
                .andExpect(jsonPath("$.data.avatarUrl").value("https://images.unsplash.com/new-avatar"));
    }

    @Test
    void updateAvatar_returns400_whenSpoofedMagicBytesRejected() throws Exception {
        UUID userId = UUID.fromString("11111111-1111-4111-8111-111111111101");
        when(currentUserProvider.getCurrentUserId()).thenReturn(userId);
        when(updateAvatarUseCase.execute(eq(userId), any()))
                .thenThrow(new BadRequestException("Formato de imagen inválido. Solo se permiten archivos reales JPEG, PNG o WebP"));

        MockMultipartFile spoofed = new MockMultipartFile("file", "evil.jpg", "image/jpeg", "fake".getBytes());

        mockMvc.perform(multipart("/api/v1/users/me/avatar")
                        .file(spoofed)
                        .with(req -> {
                            req.setMethod("PUT");
                            return req;
                        }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(400));
    }
}
