package io.github.cleciopinheiro.featureflags.evaluation;

import java.util.List;

/**
 * Immutable view of one flag in one environment: everything the evaluator needs and
 * nothing else. Snapshots are cached, so evaluation never touches the database.
 */
public record FlagSnapshot(String key, boolean enabled, int rolloutPercentage, List<TargetingRule> rules) {

    public FlagSnapshot {
        rules = rules == null ? List.of() : List.copyOf(rules);
    }
}
