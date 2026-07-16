package com.ledgercore.ledger.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Bearer-JWT security scheme for Swagger UI. Ledger-service endpoints require an
 * ADMIN token: get one from the wallet-service {@code /api/v1/auth/token} with
 * {@code {"username":"admin","roles":["ADMIN"]}}, then Authorize here.
 */
@Configuration
public class OpenApiConfig {

    private static final String SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI ledgerCoreOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("LedgerCore Ledger Service API")
                        .version("0.1.0")
                        .description("Read-only, ADMIN-only view of the authoritative ledger."))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME_NAME))
                .components(new Components().addSecuritySchemes(SCHEME_NAME,
                        new SecurityScheme()
                                .name(SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
