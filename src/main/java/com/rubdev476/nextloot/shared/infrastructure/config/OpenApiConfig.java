package com.rubdev476.nextloot.shared.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * SpringDoc OpenAPI / Swagger UI configuration for NextLoot API.
 * Publishes interactive API documentation in development (disabled in {@code prod} via
 * {@code application-prod.yaml}), declares the Bearer JWT authentication scheme, and
 * documents the Spring Security OAuth 2.0 browser redirect endpoint so developers can
 * launch or copy it directly from Swagger UI.
 */
@Configuration
public class OpenApiConfig {

    /** OpenAPI component key referencing the HTTP Bearer JWT security scheme. */
    public static final String BEARER_AUTH_SCHEME = "BearerAuth";

    /**
     * Builds the OpenAPI specification metadata and registers the Bearer JWT security scheme.
     *
     * @return configured {@link OpenAPI} descriptor consumed by SpringDoc.
     */
    @Bean
    public OpenAPI nextLootOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("NextLoot API")
                        .version("1.0.0")
                        .description("""
                                REST API for the **Next Loot** peer-to-peer Hardware & Gaming marketplace.

                                ### Autenticación rápida en Swagger (`dev`)
                                - **Opción A — Google OAuth 2.0 (navegador):** abre [Iniciar sesión con Google](/oauth2/authorization/google) en una pestaña nueva *(requiere `GOOGLE_CLIENT_ID` y `GOOGLE_CLIENT_SECRET` en `.env`)*. Al regresar, ejecuta `POST /api/v1/auth/refresh` para obtener tu JWT y pégalo en **Authorize**.
                                - **Opción B — Fallback local (`dev-login`):** ejecuta `POST /api/v1/auth/dev-login` con un correo sembrado (ej. `contacto@nexustech.io`), copia el `accessToken` y pégalo en el botón **Authorize**.
                                """)
                        .contact(new Contact().name("NextLoot Engineering")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME,
                                new SecurityScheme()
                                        .name(BEARER_AUTH_SCHEME)
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Short-lived JWT Access Token obtained via OAuth 2.0 (/api/v1/auth/refresh) or dev-login")
                        )
                );
    }

    /**
     * Appends the Spring Security filter-handled OAuth 2.0 Google authorization entry point
     * to the generated OpenAPI specification under the {@code Auth} tag so developers can
     * discover, click, or copy the browser redirect URL directly from Swagger UI.
     *
     * @return {@link OpenApiCustomizer} registering {@code GET /oauth2/authorization/google}.
     */
    @Bean
    public OpenApiCustomizer oauth2EndpointsOpenApiCustomizer() {
        return openApi -> {
            Operation googleLoginOp = new Operation()
                    .tags(List.of("Auth"))
                    .summary("Iniciar login con Google OAuth 2.0 (abrir en pestaña del navegador)")
                    .description("""
                            Redirige al flujo **OAuth 2.0 Authorization Code** de Google (solo activo cuando `GOOGLE_CLIENT_ID` y `GOOGLE_CLIENT_SECRET` están configurados; ver `GET /api/v1/auth/providers`).

                            **Importante:** No usar *Try it out* aquí porque Swagger usa `fetch()` y Google bloquea redirecciones CORS por seguridad.
                            Abre directamente este enlace en una pestaña nueva: [http://localhost:8080/oauth2/authorization/google](/oauth2/authorization/google)

                            Al finalizar el login, el backend guarda la cookie `HttpOnly` (`nextloot_refresh_token`) y puedes ejecutar `POST /api/v1/auth/refresh` aquí mismo para recibir tu Access Token JWT.
                            """)
                    .security(List.of())
                    .responses(new ApiResponses()
                            .addApiResponse("302", new ApiResponse()
                                    .description("Redirección del navegador a la pantalla de inicio de sesión de Google")));

            openApi.path("/oauth2/authorization/google", new PathItem().get(googleLoginOp));
        };
    }
}
