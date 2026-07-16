package com.ledgercore.wallet.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers a bearer-JWT security scheme so Swagger UI shows an "Authorize"
 * button and attaches the token to every request after you sign in.
 *
 * <p>Flow in Swagger: call {@code POST /api/v1/auth/token} (no auth needed),
 * copy the token, click Authorize, paste it, then all secured endpoints work.
 */
@Configuration
public class OpenApiConfig {

    private static final String SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI ledgerCoreOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("LedgerCore Wallet Service API")
                        .version("0.1.0")
                        .description("Wallets, transfers, deposits/withdrawals and reversals. "
                                + "Get a token from POST /api/v1/auth/token, then Authorize."))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME_NAME))
                .components(new Components().addSecuritySchemes(SCHEME_NAME,
                        new SecurityScheme()
                                .name(SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
