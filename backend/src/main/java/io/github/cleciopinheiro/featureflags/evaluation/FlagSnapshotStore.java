package io.github.cleciopinheiro.featureflags.evaluation;

import io.github.cleciopinheiro.featureflags.flag.FlagEnvironmentConfig;
import io.github.cleciopinheiro.featureflags.flag.FlagRepository;
import io.github.cleciopinheiro.featureflags.flag.FlagsChangedEvent;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Read model for evaluation: all active flags of an environment, keyed by flag key, cached in
 * memory (Caffeine). The evaluation hot path is a map lookup plus a hash, never a query.
 *
 * <p>The cache is cleared <em>after</em> a change commits. Clearing it inside the transaction
 * would open a window where a concurrent request reloads the old data and caches it again.
 * A short TTL ({@code spring.cache.caffeine.spec}) bounds staleness when several instances
 * run behind a load balancer.
 */
@Component
public class FlagSnapshotStore {

    static final String CACHE = "flag-snapshots";
    private static final Logger log = LoggerFactory.getLogger(FlagSnapshotStore.class);

    private final FlagRepository flags;

    public FlagSnapshotStore(FlagRepository flags) {
        this.flags = flags;
    }

    @Cacheable(CACHE)
    @Transactional(readOnly = true)
    public Map<String, FlagSnapshot> forEnvironment(Long environmentId) {
        log.debug("Loading flag snapshots for environment {}", environmentId);
        return flags.findActiveConfigs(environmentId).stream()
                .map(FlagEnvironmentConfig::toSnapshot)
                .collect(Collectors.toUnmodifiableMap(FlagSnapshot::key, Function.identity()));
    }

    @TransactionalEventListener
    @CacheEvict(cacheNames = CACHE, allEntries = true)
    public void onFlagsChanged(FlagsChangedEvent event) {
        log.debug("Flag '{}' changed; evaluation cache cleared", event.flagKey());
    }
}
