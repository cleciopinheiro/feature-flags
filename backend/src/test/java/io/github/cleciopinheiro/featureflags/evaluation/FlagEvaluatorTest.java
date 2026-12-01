package io.github.cleciopinheiro.featureflags.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FlagEvaluatorTest {

    private static final String KEY = "new-checkout";

    private static FlagSnapshot flag(boolean enabled, int percentage, TargetingRule... rules) {
        return new FlagSnapshot(KEY, enabled, percentage, List.of(rules));
    }

    private static EvaluationContext user(String id, Map<String, Object> attributes) {
        return new EvaluationContext(id, attributes);
    }

    @Test
    void missingFlagIsFalse() {
        EvaluationResult result = FlagEvaluator.evaluate(KEY, null, user("u1", Map.of()));

        assertThat(result.value()).isFalse();
        assertThat(result.reason()).isEqualTo(Reason.FLAG_NOT_FOUND);
    }

    @Test
    void disabledFlagIsFalseEvenWhenARuleMatches() {
        var rule = new TargetingRule("country", Operator.IN, List.of("BR"));

        EvaluationResult result = FlagEvaluator.evaluate(KEY, flag(false, 100, rule), user("u1", Map.of("country", "BR")));

        assertThat(result.value()).isFalse();
        assertThat(result.reason()).isEqualTo(Reason.DISABLED);
    }

    @Test
    void fullRolloutDoesNotNeedATargetingKey() {
        EvaluationResult result = FlagEvaluator.evaluate(KEY, flag(true, 100), EvaluationContext.empty());

        assertThat(result.value()).isTrue();
        assertThat(result.reason()).isEqualTo(Reason.FULL_ROLLOUT);
    }

    @Test
    void partialRolloutWithoutTargetingKeyIsFalse() {
        EvaluationResult result = FlagEvaluator.evaluate(KEY, flag(true, 50), EvaluationContext.empty());

        assertThat(result.value()).isFalse();
        assertThat(result.reason()).isEqualTo(Reason.MISSING_TARGETING_KEY);
    }

    @Test
    void zeroPercentIsFalseForEveryone() {
        boolean anyOn = IntStream.range(0, 1_000)
                .anyMatch(i -> FlagEvaluator.evaluate(KEY, flag(true, 0), user("user-" + i, Map.of())).value());

        assertThat(anyOn).isFalse();
    }

    @Test
    void firstMatchingRuleWinsOverRollout() {
        var internal = new TargetingRule("email", Operator.ENDS_WITH, List.of("@mybank.com.br"));
        var beta = new TargetingRule("plan", Operator.IN, List.of("beta"));

        EvaluationResult result = FlagEvaluator.evaluate(KEY, flag(true, 0, internal, beta),
                user("u1", Map.of("plan", "beta")));

        assertThat(result.value()).isTrue();
        assertThat(result.reason()).isEqualTo(Reason.TARGETING_MATCH);
        assertThat(result.ruleIndex()).isEqualTo(1);
    }

    @Test
    void rulesCanTargetTheTargetingKey() {
        var allowList = new TargetingRule("targetingKey", Operator.IN, List.of("u1", "u2"));

        assertThat(FlagEvaluator.evaluate(KEY, flag(true, 0, allowList), user("u2", Map.of())).value()).isTrue();
        assertThat(FlagEvaluator.evaluate(KEY, flag(true, 0, allowList), user("u3", Map.of())).value()).isFalse();
    }

    @Nested
    class Operators {

        @ParameterizedTest(name = "{1} {2} {0} -> {3}")
        @CsvSource({
                "BR,      IN,          BR;PT,           true",
                "AR,      IN,          BR;PT,           false",
                "AR,      NOT_IN,      BR;PT,           true",
                "BR,      NOT_IN,      BR;PT,           false",
                "ana@mybank.com.br, ENDS_WITH, @mybank.com.br, true",
                "ana@gmail.com,     ENDS_WITH, @mybank.com.br, false",
                "2.5.1,   STARTS_WITH, 2.;3.,           true",
                "1.9.0,   STARTS_WITH, 2.;3.,           false",
                "premium-annual, CONTAINS, premium,     true",
                "basic,   CONTAINS,    premium,         false",
        })
        void matches(String actual, Operator operator, String values, boolean expected) {
            var rule = new TargetingRule("attr", operator, List.of(values.split(";")));

            assertThat(rule.matches(user("u1", Map.of("attr", actual)))).isEqualTo(expected);
        }

        @Test
        void missingAttributeNeverMatchesNotEvenNotIn() {
            var rule = new TargetingRule("country", Operator.NOT_IN, List.of("AR"));

            assertThat(rule.matches(user("u1", Map.of()))).isFalse();
        }

        @Test
        void nonStringAttributesAreComparedAsText() {
            var rule = new TargetingRule("age", Operator.IN, List.of("42"));

            assertThat(rule.matches(user("u1", Map.of("age", 42)))).isTrue();
        }
    }

    @Nested
    class PercentageRollout {

        @Test
        void isStickyForTheSameUser() {
            FlagSnapshot flag = flag(true, 50);
            boolean first = FlagEvaluator.evaluate(KEY, flag, user("user-42", Map.of())).value();

            for (int i = 0; i < 100; i++) {
                assertThat(FlagEvaluator.evaluate(KEY, flag, user("user-42", Map.of())).value()).isEqualTo(first);
            }
        }

        @Test
        void distributesUsersCloseToThePercentage() {
            int users = 100_000;
            long on = IntStream.range(0, users)
                    .filter(i -> FlagEvaluator.evaluate(KEY, flag(true, 30), user("user-" + i, Map.of())).value())
                    .count();

            assertThat((double) on / users).isCloseTo(0.30, within(0.01));
        }

        @Test
        void raisingThePercentageNeverRemovesUsers() {
            List<String> users = IntStream.range(0, 10_000).mapToObj(i -> "user-" + i).toList();

            for (String id : users) {
                boolean at10 = FlagEvaluator.evaluate(KEY, flag(true, 10), user(id, Map.of())).value();
                boolean at50 = FlagEvaluator.evaluate(KEY, flag(true, 50), user(id, Map.of())).value();
                if (at10) {
                    assertThat(at50).as("user %s was in the 10%% rollout but not in the 50%% one", id).isTrue();
                }
            }
        }

        @Test
        void eachFlagGetsAnIndependentCohort() {
            List<String> users = IntStream.range(0, 10_000).mapToObj(i -> "user-" + i).toList();

            long inBoth = users.stream()
                    .filter(id -> FlagEvaluator.bucket("flag-a", id) < 10 && FlagEvaluator.bucket("flag-b", id) < 10)
                    .count();

            // Independent 10% cohorts overlap in ~1% of users, not 10%.
            assertThat(inBoth).isBetween(50L, 150L);
        }

        @Test
        void bucketIsAlwaysBetweenZeroAndNinetyNine() {
            IntStream.range(0, 50_000).forEach(i ->
                    assertThat(FlagEvaluator.bucket(KEY, "user-" + i)).isBetween(0, 99));
        }
    }
}
