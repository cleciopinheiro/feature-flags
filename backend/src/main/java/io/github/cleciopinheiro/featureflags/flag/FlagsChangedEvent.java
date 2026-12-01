package io.github.cleciopinheiro.featureflags.flag;

/** Published when any flag configuration changes; consumed after the transaction commits. */
public record FlagsChangedEvent(String flagKey) {
}
