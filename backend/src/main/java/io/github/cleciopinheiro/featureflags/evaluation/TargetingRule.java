package io.github.cleciopinheiro.featureflags.evaluation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * "Turn the flag on when {@code attribute} {@code operator} {@code values}", for example
 * {@code country IN [BR, PT]} or {@code email ENDS_WITH [@mybank.com.br]}.
 */
public record TargetingRule(
        @NotBlank @Size(max = 100) String attribute,
        @NotNull Operator operator,
        @NotEmpty @Size(max = 500) List<@NotBlank @Size(max = 200) String> values) {

    public TargetingRule {
        values = values == null ? List.of() : List.copyOf(values);
    }

    public boolean matches(EvaluationContext context) {
        return context.attribute(attribute)
                .map(actual -> operator.matches(actual, values))
                // A missing attribute never matches, not even NOT_IN: we cannot tell
                // whether the subject is outside the list, so we do not enable the flag.
                .orElse(false);
    }
}
