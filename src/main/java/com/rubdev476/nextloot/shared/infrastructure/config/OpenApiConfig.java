package com.rubdev476.nextloot.shared.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * SpringDoc OpenAPI / Swagger UI configuration for NextLoot API.
 * Publishes interactive API documentation in development (disabled in {@code prod} via
 * {@code application-prod.yaml}) and declares the Bearer JWT authentication scheme
 * used by protected endpoints.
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
                        .description("REST API for the Next Loot peer-to-peer Hardware & Gaming marketplace")
                        .contact(new Contact().name("NextLoot Engineering")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME,
                                new SecurityScheme()
                                        .name(BEARER_AUTH_SCHEME)
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Short-lived JWT Access Token obtained via OAuth 2.0 or dev-login")
                        )
                );
    }
}
