package io.github.cleciopinheiro.featureflags.evaluation;

/** Why an evaluation returned the value it did. Invaluable when debugging "why am I not seeing the feature?". */
public enum Reason {
    /** The flag does not exist (or is archived): the safe default {@code false} is returned. */
    FLAG_NOT_FOUND,
    /** The flag is turned off in this environment. */
    DISABLED,
    /** A targeting rule matched the context. */
    TARGETING_MATCH,
    /** The flag is on for 100% of the traffic. */
    FULL_ROLLOUT,
    /** The subject's bucket fell inside (value true) or outside (value false) the rollout percentage. */
    PERCENTAGE_ROLLOUT,
    /** A partial rollout needs a targeting key to pick a bucket, and none was given. */
    MISSING_TARGETING_KEY
}
