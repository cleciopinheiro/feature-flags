package io.github.cleciopinheiro.featureflags.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Admin users and JWT settings. Users come from configuration to keep the project
 * self-contained; in a real deployment this is where an identity provider (Keycloak, Entra ID,
 * Okta) would plug in through Spring Security's OAuth2 resource server support.
 */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record SecurityProperties(
        @NotBlank @Size(min = 32, message = "must have at least 32 characters (256 bits) for HS256") String jwtSecret,
        @NotNull Duration tokenTtl,
        @NotEmpty List<@Valid User> users) {

    public record User(@NotBlank String username, @NotBlank String password, @NotNull Role role) {
    }

    public enum Role {
        /** Can read and change everything. */
        ADMIN,
        /** Read-only access to the admin API. */
        VIEWER
    }
}
