package com.helpdeskpro.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * All app-specific settings, bound from application.yml / environment variables (12-factor config).
 */
@Validated
@ConfigurationProperties(prefix = "helpdesk")
public record HelpdeskProperties(
        @NotNull Jwt jwt,
        @NotNull AutoClose autoClose,
        boolean seedDemoData
) {
    public record Jwt(@NotBlank String secret, @NotNull Duration ttl) { }

    /** Resolved tickets with no reply for {@code after} are closed automatically. */
    public record AutoClose(@NotNull Duration after) { }
}
