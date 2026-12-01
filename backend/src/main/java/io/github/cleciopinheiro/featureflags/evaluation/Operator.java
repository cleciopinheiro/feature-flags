package io.github.cleciopinheiro.featureflags.evaluation;

import java.util.List;
import java.util.function.BiPredicate;

/** Comparison used by a targeting rule. Comparisons are case-sensitive. */
public enum Operator {
    IN((actual, value) -> actual.equals(value)),
    NOT_IN((actual, value) -> actual.equals(value)),
    STARTS_WITH(String::startsWith),
    ENDS_WITH(String::endsWith),
    CONTAINS(String::contains);

    private final BiPredicate<String, String> test;

    Operator(BiPredicate<String, String> test) {
        this.test = test;
    }

    /**
     * True when {@code actual} matches any of {@code values}. {@link #NOT_IN} is the
     * negation of {@link #IN}: it matches when the value is not in the list.
     */
    public boolean matches(String actual, List<String> values) {
        boolean anyMatch = values.stream().anyMatch(value -> test.test(actual, value));
        return this == NOT_IN ? !anyMatch : anyMatch;
    }
}
