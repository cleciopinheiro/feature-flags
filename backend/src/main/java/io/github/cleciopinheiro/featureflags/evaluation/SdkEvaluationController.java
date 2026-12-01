package io.github.cleciopinheiro.featureflags.evaluation;

import io.github.cleciopinheiro.featureflags.environment.Environment;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints used by applications (SDKs). Authenticated by the environment's SDK key in the
 * {@code X-API-Key} header; the key alone decides which environment is evaluated.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "SDK evaluation", description = "Authenticate with the environment's SDK key (X-API-Key header)")
@SecurityRequirement(name = "sdkKey")
public class SdkEvaluationController {

    private final EvaluationService service;

    public SdkEvaluationController(EvaluationService service) {
        this.service = service;
    }

    @PostMapping("/flags/{flagKey}/evaluate")
    @Operation(summary = "Evaluate one flag",
            description = "Unknown flags are not an error: they evaluate to false with reason FLAG_NOT_FOUND.")
    public EvaluationResult evaluate(@AuthenticationPrincipal Environment environment, @PathVariable String flagKey,
            @RequestBody(required = false) EvaluationContext context) {
        return service.evaluate(environment, flagKey, orEmpty(context));
    }

    @PostMapping("/evaluate")
    @Operation(summary = "Evaluate every active flag for a context")
    public BulkEvaluationResponse evaluateAll(@AuthenticationPrincipal Environment environment,
            @RequestBody(required = false) EvaluationContext context) {
        return new BulkEvaluationResponse(environment.getKey(), service.evaluateAll(environment, orEmpty(context)));
    }

    static EvaluationContext orEmpty(EvaluationContext context) {
        return context == null ? EvaluationContext.empty() : context;
    }

    public record BulkEvaluationResponse(String environment, Map<String, EvaluationResult> flags) {
    }
}
