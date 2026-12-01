package io.github.cleciopinheiro.featureflags.evaluation;

import io.github.cleciopinheiro.featureflags.environment.Environment;
import io.github.cleciopinheiro.featureflags.environment.EnvironmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lets people in the admin UI test "what would user X get?" without holding an SDK key.
 * Uses exactly the same evaluation path as the SDK endpoints.
 */
@RestController
@RequestMapping("/api/admin/playground")
@Tag(name = "Playground")
public class PlaygroundController {

    private final EnvironmentService environments;
    private final EvaluationService evaluation;

    public PlaygroundController(EnvironmentService environments, EvaluationService evaluation) {
        this.environments = environments;
        this.evaluation = evaluation;
    }

    @PostMapping("/evaluate")
    @Operation(summary = "Evaluate every active flag in an environment for a context")
    public Map<String, EvaluationResult> evaluate(@Valid @RequestBody PlaygroundRequest request) {
        Environment environment = environments.getByKey(request.environment());
        return evaluation.evaluateAll(environment, SdkEvaluationController.orEmpty(request.context()));
    }

    public record PlaygroundRequest(@NotBlank String environment, EvaluationContext context) {
    }
}
