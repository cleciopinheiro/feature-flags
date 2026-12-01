package io.github.cleciopinheiro.featureflags.evaluation;

import java.util.List;

/**
 * Pure evaluation logic: no I/O, no Spring, no state. Given a flag snapshot and a context it
 * always returns the same answer, which keeps it trivial to test and safe to run on the hot
 * path.
 *
 * <p>Order of evaluation:
 * <ol>
 *   <li>flag missing → {@code false} ({@link Reason#FLAG_NOT_FOUND})</li>
 *   <li>flag disabled in the environment → {@code false} ({@link Reason#DISABLED})</li>
 *   <li>first matching targeting rule → {@code true} ({@link Reason#TARGETING_MATCH})</li>
 *   <li>rollout percentage: 100 → {@code true}, 0 → {@code false}, otherwise the
 *       subject's bucket decides ({@link Reason#PERCENTAGE_ROLLOUT})</li>
 * </ol>
 */
public final class FlagEvaluator {

    private FlagEvaluator() {
    }

    public static EvaluationResult evaluate(String flagKey, FlagSnapshot flag, EvaluationContext context) {
        if (flag == null) {
            return EvaluationResult.of(flagKey, false, Reason.FLAG_NOT_FOUND);
        }
        if (!flag.enabled()) {
            return EvaluationResult.of(flagKey, false, Reason.DISABLED);
        }

        List<TargetingRule> rules = flag.rules();
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).matches(context)) {
                return new EvaluationResult(flagKey, true, Reason.TARGETING_MATCH, i, null);
            }
        }

        int percentage = flag.rolloutPercentage();
        if (percentage >= 100) {
            return EvaluationResult.of(flagKey, true, Reason.FULL_ROLLOUT);
        }
        if (!context.hasTargetingKey()) {
            return EvaluationResult.of(flagKey, false, Reason.MISSING_TARGETING_KEY);
        }
        int bucket = bucket(flagKey, context.targetingKey());
        return new EvaluationResult(flagKey, bucket < percentage, Reason.PERCENTAGE_ROLLOUT, null, bucket);
    }

    /**
     * Deterministic bucket in [0, 100) for a subject. The flag key is part of the hash so that
     * each flag gets an independent cohort: the same 10% of users do not get every
     * experiment. Raising the percentage only adds users; nobody already in the rollout drops
     * out.
     */
    public static int bucket(String flagKey, String targetingKey) {
        int hash = MurmurHash3.hash32(flagKey + ":" + targetingKey);
        return (int) (Integer.toUnsignedLong(hash) % 100);
    }
}
