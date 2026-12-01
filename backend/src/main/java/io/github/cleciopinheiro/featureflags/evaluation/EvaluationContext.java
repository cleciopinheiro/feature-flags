package io.github.cleciopinheiro.featureflags.evaluation;

import java.util.Map;
import java.util.Optional;

/**
 * Who (or what) a flag is being evaluated for. The names follow the OpenFeature
 * specification: {@code targetingKey} identifies the subject (usually a user id) and is the
 * input of percentage rollouts; {@code attributes} feed the targeting rules.
 */
public record EvaluationContext(String targetingKey, Map<String, Object> attributes) {

    public static final String TARGETING_KEY_ATTRIBUTE = "targetingKey";

    public EvaluationContext {
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    public static EvaluationContext empty() {
        return new EvaluationContext(null, Map.of());
    }

    public boolean hasTargetingKey() {
        return targetingKey != null && !targetingKey.isBlank();
    }

    /** Attribute value as text; {@code targetingKey} can also be used in rules. */
    public Optional<String> attribute(String name) {
        if (TARGETING_KEY_ATTRIBUTE.equals(name)) {
            return Optional.ofNullable(targetingKey);
        }
        Object value = attributes.get(name);
        return value == null ? Optional.empty() : Optional.of(String.valueOf(value));
    }
}
