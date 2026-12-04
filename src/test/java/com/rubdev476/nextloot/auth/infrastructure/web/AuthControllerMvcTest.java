package com.rubdev476.nextloot.auth.infrastructure.web;

import com.rubdev476.nextloot.auth.application.LogoutUseCase;
import com.rubdev476.nextloot.auth.application.RefreshSessionUseCase;
import com.rubdev476.nextloot.auth.domain.IssuedSession;
import com.rubdev476.nextloot.auth.infrastructure.jwt.JwtAuthenticationFilter;
import com.rubdev476.nextloot.auth.infrastructure.oauth2.OAuth2ClientConfig;
import com.rubdev476.nextloot.shared.domain.UnauthorizedException;
import com.rubdev476.nextloot.shared.infrastructure.security.RateLimitFilter;
import com.rubdev476.nextloot.shared.infrastructure.web.GlobalExceptionHandler;
import com.rubdev476.nextloot.user.domain.AuthProvider;
import com.rubdev476.nextloot.user.domain.OAuthUserProfile;
import com.rubdev476.nextloot.user.domain.User;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = AuthController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {JwtAuthenticationFilter.class, RateLimitFilter.class}
        )
)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, RefreshCookieHelper.class})
class AuthControllerMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RefreshSessionUseCase refreshSessionUseCase;

    @MockitoBean
    private LogoutUseCase logoutUseCase;

    @MockitoBean
    private OAuth2ClientConfig.OAuth2ProvidersStatus oauth2ProvidersStatus;

    @Test
    void getProviders_returns200WithRuntimeCapabilities() throws Exception {
        when(oauth2ProvidersStatus.googleEnabled()).thenReturn(true);
        when(oauth2ProvidersStatus.googleAuthorizationUrl()).thenReturn("/oauth2/authorization/google");

        mockMvc.perform(get("/api/v1/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.data.googleEnabled").value(true))
                .andExpect(jsonPath("$.data.googleAuthorizationUrl").value("/oauth2/authorization/google"));
    }

    @Test
    void refresh_returns200WithRotatedHttpOnlyCookie_whenValidCookieSent() throws Exception {
        User user = User.registerFromOAuth(new OAuthUserProfile(
                AuthProvider.GOOGLE, "sub-1", "player@nextloot.io", "Player One", null
        ));
        IssuedSession rotated = new IssuedSession("fresh-jwt", 900L, "rotated-opaque-token", 604_800L, user);
        when(refreshSessionUseCase.execute(eq("initial-opaque-token"), any(), any())).thenReturn(rotated);

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("nextloot_refresh_token", "initial-opaque-token")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("nextloot_refresh_token=rotated-opaque-token"),
                        containsString("HttpOnly"),
                        containsString("Path=/api/v1/auth"),
                        containsString("SameSite=Lax")
                )))
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.data.accessToken").value("fresh-jwt"))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"));
    }

    @Test
    void refresh_returns401AndClearsCookie_whenReuseDetectedOrExpired() throws Exception {
        when(refreshSessionUseCase.execute(eq("replayed-token"), any(), any()))
                .thenThrow(new UnauthorizedException("Se detectó reutilización de sesión"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("nextloot_refresh_token", "replayed-token")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("nextloot_refresh_token="),
                        containsString("Max-Age=0")
                )))
                .andExpect(jsonPath("$.error").value(true))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void logout_returns200AndClearsHttpOnlyCookie() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(new Cookie("nextloot_refresh_token", "active-token")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("nextloot_refresh_token="),
                        containsString("Max-Age=0"),
                        containsString("HttpOnly"),
                        containsString("Path=/api/v1/auth")
                )))
                .andExpect(jsonPath("$.error").value(false))
                .andExpect(jsonPath("$.message").value("Sesión cerrada exitosamente"));

        verify(logoutUseCase).execute(eq("active-token"), any(), any());
    }
}
