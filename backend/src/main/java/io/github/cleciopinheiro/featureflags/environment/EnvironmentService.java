package io.github.cleciopinheiro.featureflags.environment;

import io.github.cleciopinheiro.featureflags.audit.AuditService;
import io.github.cleciopinheiro.featureflags.common.NotFoundException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EnvironmentService {

    static final String API_KEY_CACHE = "environments-by-api-key";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EnvironmentRepository repository;
    private final AuditService auditService;

    public EnvironmentService(EnvironmentRepository repository, AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Environment> findAll() {
        return repository.findAllByOrderBySortOrderAsc();
    }

    @Transactional(readOnly = true)
    public Environment getByKey(String key) {
        return repository.findByKey(key)
                .orElseThrow(() -> new NotFoundException("Environment '%s' not found".formatted(key)));
    }

    /** Called on every SDK request, so it is cached (see {@code spring.cache.caffeine.spec}). */
    @Cacheable(API_KEY_CACHE)
    @Transactional(readOnly = true)
    public Optional<Environment> findByApiKey(String apiKey) {
        return repository.findByApiKey(apiKey);
    }

    /** Issues a new SDK key; the old one stops working as soon as the cache entry is cleared. */
    @Transactional
    @CacheEvict(cacheNames = API_KEY_CACHE, allEntries = true)
    public Environment rotateApiKey(String key) {
        Environment environment = getByKey(key);
        environment.setApiKey(newApiKey(environment.getKey()));
        auditService.record("API_KEY_ROTATED", null, environment.getKey(), Map.of());
        return environment;
    }

    static String newApiKey(String environmentKey) {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        String prefix = environmentKey.length() > 3 ? environmentKey.substring(0, 3) : environmentKey;
        return "sdk-" + prefix + "-" + HexFormat.of().formatHex(bytes);
    }
}
