package io.github.cleciopinheiro.featureflags.flag;

import io.github.cleciopinheiro.featureflags.evaluation.TargetingRule;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Request and response bodies of the admin flag API. */
public final class FlagDtos {

    private FlagDtos() {
    }

    public record CreateFlagRequest(
            @NotBlank
            @Pattern(regexp = "^[a-z0-9][a-z0-9._-]{1,99}$",
                    message = "must be 2-100 characters: lowercase letters, digits, '.', '_' or '-'")
            String key,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description) {
    }

    public record UpdateFlagRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description) {
    }

    /**
     * Full replacement of a flag's configuration in one environment. {@code version} must be
     * the version the client read; if someone saved in between, the request fails with 409.
     */
    public record UpdateEnvironmentConfigRequest(
            boolean enabled,
            @Min(0) @Max(100) int rolloutPercentage,
            @NotNull @Size(max = 50) List<@Valid @NotNull TargetingRule> rules,
            @NotNull Long version) {
    }

    public record EnvironmentConfigResponse(
            boolean enabled, int rolloutPercentage, List<TargetingRule> rules, long version, Instant updatedAt) {

        static EnvironmentConfigResponse from(FlagEnvironmentConfig config) {
            return new EnvironmentConfigResponse(config.isEnabled(), config.getRolloutPercentage(), config.getRules(),
                    config.getVersion(), config.getUpdatedAt());
        }
    }

    public record FlagResponse(
            String key,
            String name,
            String description,
            boolean archived,
            Instant createdAt,
            Instant updatedAt,
            Map<String, EnvironmentConfigResponse> environments) {

        static FlagResponse from(Flag flag) {
            Map<String, EnvironmentConfigResponse> environments = new LinkedHashMap<>();
            flag.getConfigs().stream()
                    .sorted(Comparator.comparingInt(c -> c.getEnvironment().getSortOrder()))
                    .forEach(c -> environments.put(c.getEnvironment().getKey(), EnvironmentConfigResponse.from(c)));
            return new FlagResponse(flag.getKey(), flag.getName(), flag.getDescription(), flag.isArchived(),
                    flag.getCreatedAt(), flag.getUpdatedAt(), environments);
        }
    }
}
