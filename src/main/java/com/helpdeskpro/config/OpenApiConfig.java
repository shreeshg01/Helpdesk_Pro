package com.helpdeskpro.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/** Swagger UI at /swagger-ui.html, with an "Authorize" button that takes a JWT. */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "HelpDesk Pro API", version = "1.0",
                description = "Support tickets: auth, ticket lifecycle, comments, users. "
                        + "Log in via POST /api/auth/login, then click Authorize and paste the token."),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig { }
