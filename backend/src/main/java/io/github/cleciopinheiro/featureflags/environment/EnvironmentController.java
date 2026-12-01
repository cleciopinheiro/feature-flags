package io.github.cleciopinheiro.featureflags.environment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/environments")
@Tag(name = "Environments")
public class EnvironmentController {

    private final EnvironmentService service;

    public EnvironmentController(EnvironmentService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List environments", description = "SDK keys are only shown in full to admins.")
    public List<EnvironmentResponse> list(Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return service.findAll().stream().map(e -> EnvironmentResponse.from(e, admin)).toList();
    }

    @PostMapping("/{key}/rotate-key")
    @Operation(summary = "Rotate the SDK key of an environment")
    public EnvironmentResponse rotateKey(@PathVariable String key) {
        return EnvironmentResponse.from(service.rotateApiKey(key), true);
    }

    public record EnvironmentResponse(String key, String name, String apiKey) {

        static EnvironmentResponse from(Environment environment, boolean showApiKey) {
            String apiKey = environment.getApiKey();
            String shown = showApiKey ? apiKey : apiKey.substring(0, Math.min(8, apiKey.length())) + "…";
            return new EnvironmentResponse(environment.getKey(), environment.getName(), shown);
        }
    }
}
