package io.github.cleciopinheiro.featureflags.flag;

import io.github.cleciopinheiro.featureflags.audit.AuditService;
import io.github.cleciopinheiro.featureflags.common.ConflictException;
import io.github.cleciopinheiro.featureflags.common.NotFoundException;
import io.github.cleciopinheiro.featureflags.environment.Environment;
import io.github.cleciopinheiro.featureflags.environment.EnvironmentService;
import io.github.cleciopinheiro.featureflags.flag.FlagDtos.CreateFlagRequest;
import io.github.cleciopinheiro.featureflags.flag.FlagDtos.EnvironmentConfigResponse;
import io.github.cleciopinheiro.featureflags.flag.FlagDtos.FlagResponse;
import io.github.cleciopinheiro.featureflags.flag.FlagDtos.UpdateEnvironmentConfigRequest;
import io.github.cleciopinheiro.featureflags.flag.FlagDtos.UpdateFlagRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlagService {

    private final FlagRepository flags;
    private final EnvironmentService environments;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public FlagService(FlagRepository flags, EnvironmentService environments, AuditService audit,
            ApplicationEventPublisher events, Clock clock) {
        this.flags = flags;
        this.environments = environments;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<FlagResponse> search(String search, boolean includeArchived) {
        String term = search == null || search.isBlank() ? null : search.trim();
        return flags.search(term, includeArchived).stream().map(FlagResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public FlagResponse get(String key) {
        return FlagResponse.from(load(key));
    }

    @Transactional
    public FlagResponse create(CreateFlagRequest request) {
        if (flags.existsByKey(request.key())) {
            throw new ConflictException("A flag with key '%s' already exists".formatted(request.key()));
        }
        Instant now = Instant.now(clock);
        Flag flag = new Flag(request.key(), request.name(), request.description(), now);
        // Every flag exists in every environment, starting disabled: safe by default.
        for (Environment environment : environments.findAll()) {
            flag.addEnvironment(environment, now);
        }
        flags.saveAndFlush(flag);
        audit.record("FLAG_CREATED", flag.getKey(), null,
                details("name", flag.getName(), "description", flag.getDescription()));
        events.publishEvent(new FlagsChangedEvent(flag.getKey()));
        return FlagResponse.from(flag);
    }

    @Transactional
    public FlagResponse update(String key, UpdateFlagRequest request) {
        Flag flag = load(key);
        Map<String, Object> before = details("name", flag.getName(), "description", flag.getDescription());
        flag.rename(request.name(), request.description(), Instant.now(clock));
        flags.flush();
        audit.record("FLAG_UPDATED", key, null,
                details("before", before, "after", details("name", flag.getName(), "description",
                        flag.getDescription())));
        return FlagResponse.from(flag);
    }

    @Transactional
    public EnvironmentConfigResponse updateEnvironment(String key, String environmentKey,
            UpdateEnvironmentConfigRequest request) {
        Flag flag = load(key);
        FlagEnvironmentConfig config = flag.configFor(environmentKey)
                .orElseThrow(() -> new NotFoundException("Environment '%s' not found".formatted(environmentKey)));

        if (config.getVersion() != request.version()) {
            throw new ConflictException(("Flag '%s' was changed in '%s' by someone else (version %d, you sent %d). "
                    + "Reload it and try again.").formatted(key, environmentKey, config.getVersion(),
                    request.version()));
        }

        EnvironmentConfigResponse before = EnvironmentConfigResponse.from(config);
        config.update(request.enabled(), request.rolloutPercentage(), request.rules(), Instant.now(clock));
        flags.flush(); // bumps @Version now, so the response carries the new version
        EnvironmentConfigResponse after = EnvironmentConfigResponse.from(config);

        audit.record("CONFIG_UPDATED", key, environmentKey, details("before", auditView(before), "after",
                auditView(after)));
        events.publishEvent(new FlagsChangedEvent(key));
        return after;
    }

    @Transactional
    public FlagResponse setArchived(String key, boolean archived) {
        Flag flag = load(key);
        if (flag.isArchived() != archived) {
            flag.setArchived(archived, Instant.now(clock));
            flags.flush();
            audit.record(archived ? "FLAG_ARCHIVED" : "FLAG_RESTORED", key, null, Map.of());
            events.publishEvent(new FlagsChangedEvent(key));
        }
        return FlagResponse.from(flag);
    }

    private Flag load(String key) {
        return flags.findByKey(key).orElseThrow(() -> new NotFoundException("Flag '%s' not found".formatted(key)));
    }

    private static Map<String, Object> auditView(EnvironmentConfigResponse config) {
        return details("enabled", config.enabled(), "rolloutPercentage", config.rolloutPercentage(), "rules",
                config.rules());
    }

    /** Like {@code Map.of}, but allows null values (descriptions are optional). */
    private static Map<String, Object> details(Object... keyValues) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
