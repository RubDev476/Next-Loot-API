package com.rubdev476.nextloot.shared.infrastructure.security;

import com.rubdev476.nextloot.auth.infrastructure.jwt.JwtAuthenticationFilter;
import com.rubdev476.nextloot.auth.infrastructure.jwt.JwtTokenAdapter;
import com.rubdev476.nextloot.product.application.CreateProductUseCase;
import com.rubdev476.nextloot.product.application.DeleteProductUseCase;
import com.rubdev476.nextloot.product.application.GetProductUseCase;
import com.rubdev476.nextloot.product.application.SearchProductsUseCase;
import com.rubdev476.nextloot.product.application.UpdateProductUseCase;
import com.rubdev476.nextloot.product.infrastructure.web.ProductController;
import com.rubdev476.nextloot.shared.infrastructure.idempotency.IdempotencyService;
import com.rubdev476.nextloot.shared.infrastructure.web.ErrorResponseWriter;
import com.rubdev476.nextloot.shared.infrastructure.web.GlobalExceptionHandler;
import com.rubdev476.nextloot.shared.infrastructure.web.PageResponse;
import com.rubdev476.nextloot.user.application.GetUserProfileUseCase;
import com.rubdev476.nextloot.user.application.OwnUserProfileView;
import com.rubdev476.nextloot.user.application.PublicUserProfileView;
import com.rubdev476.nextloot.user.application.UpdateAvatarUseCase;
import com.rubdev476.nextloot.user.application.UpdateOwnProfileUseCase;
import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.Role;
import com.rubdev476.nextloot.user.domain.User;
import com.rubdev476.nextloot.user.domain.UserType;
import com.rubdev476.nextloot.user.infrastructure.web.UserController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {UserController.class, ProductController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtTokenAdapter.class,
        RateLimitFilter.class,
        ErrorResponseWriter.class,
        GlobalExceptionHandler.class,
        SecurityContextCurrentUserProvider.class
})
@TestPropertySource(properties = {
        "nextloot.security.jwt.secret=nextloot-security-mvc-test-secret-key-min-32-bytes-ok",
        "nextloot.security.jwt.issuer=nextloot-api",
        "nextloot.security.jwt.access-token-ttl-minutes=15",
        "nextloot.security.observability.metrics-public=false",
        "nextloot.security.rate-limit.api.capacity=100",
        "nextloot.security.rate-limit.auth.capacity=50"
})
class SecurityMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenAdapter jwtTokenAdapter;

    @MockitoBean
    private GetUserProfileUseCase getUserProfileUseCase;

    @MockitoBean
    private UpdateOwnProfileUseCase updateOwnProfileUseCase;

    @MockitoBean
    private UpdateAvatarUseCase updateAvatarUseCase;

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
    private IdempotencyService idempotencyService;

    @Test
    void getOwnProfile_returns401WithOwaspHeaders_whenNoJwtProvided() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().exists("Content-Security-Policy"))
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void createProduct_returns401_whenUnauthenticated() throws Exception {
        mockMvc.perform(post("/api/v1/products"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void searchProducts_returns200Publicly_whenNoJwtProvided() throws Exception {
        when(searchProductsUseCase.searchPublicCatalog(any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 12, 0L, 0, true, true));

        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value(false));
    }

    @Test
    void getPublicProfile_returns200Publicly_whileUsersMeRemainsProtected() throws Exception {
        UUID sellerId = UUID.fromString("11111111-1111-4111-8111-111111111101");
        when(getUserProfileUseCase.getPublicProfile(sellerId))
                .thenReturn(new PublicUserProfileView(
                        sellerId, "Nexus Tech", "contacto@nexustech.io", "+52 55 4912 8841",
                        null, UserType.PARTICULAR, null, true, List.of(Role.ROLE_USER), 2L, Instant.now()
                ));

        mockMvc.perform(get("/api/v1/users/{id}", sellerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Nexus Tech"));

        // Ensure /users/me is never accidentally matched by GET /users/*
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getOwnProfile_returns200ResolvingPrincipalFromJwt_whenValidBearerProvided() throws Exception {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-ok", "valid@nextloot.io", "Valid User", null
        ));
        String jwt = jwtTokenAdapter.generateAccessToken(user);

        when(getUserProfileUseCase.getOwnProfile(user.getId()))
                .thenReturn(new OwnUserProfileView(
                        user.getId(), AuthProvider.GOOGLE, "Valid User", "valid@nextloot.io",
                        null, null, false, UserType.PARTICULAR, null, false, true, true,
                        List.of(Role.ROLE_USER), Instant.now(), Instant.now()
                ));

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.data.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.data.email").value("valid@nextloot.io"));
    }

    @Test
    void getOwnProfile_returns401_whenTamperedBearerTokenProvided() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.signature"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void actuatorPrometheus_returns403_whenRoleUserRequestsRestrictedProdMetrics() throws Exception {
        User regularUser = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-user", "normal@nextloot.io", "Normal User", null
        ));
        String jwt = jwtTokenAdapter.generateAccessToken(regularUser);

        mockMvc.perform(get("/actuator/prometheus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(403));
    }
}
