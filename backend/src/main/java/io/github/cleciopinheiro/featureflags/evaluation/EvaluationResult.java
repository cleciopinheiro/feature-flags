package io.github.cleciopinheiro.featureflags.evaluation;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Outcome of one evaluation.
 *
 * @param ruleIndex index of the matching rule, when {@code reason} is {@link Reason#TARGETING_MATCH}
 * @param bucket    the subject's bucket (0-99), when the rollout percentage was used
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record EvaluationResult(String flagKey, boolean value, Reason reason, Integer ruleIndex, Integer bucket) {

    static EvaluationResult of(String flagKey, boolean value, Reason reason) {
        return new EvaluationResult(flagKey, value, reason, null, null);
    }
}
