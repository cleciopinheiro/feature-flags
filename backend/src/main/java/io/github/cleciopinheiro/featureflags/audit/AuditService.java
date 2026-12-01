package io.github.cleciopinheiro.featureflags.audit;

import io.github.cleciopinheiro.featureflags.common.PageResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final Clock clock;

    public AuditService(AuditEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Records a change. It joins the caller's transaction on purpose: the change and its
     * audit entry are committed together, or not at all.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, String flagKey, String environmentKey, Map<String, Object> details) {
        repository.save(new AuditEvent(Instant.now(clock), currentActor(), action, flagKey, environmentKey, details));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEventResponse> find(String flagKey, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        var result = flagKey == null || flagKey.isBlank()
                ? repository.findAllByOrderByOccurredAtDescIdDesc(pageable)
                : repository.findByFlagKeyOrderByOccurredAtDescIdDesc(flagKey, pageable);
        return PageResponse.of(result.map(AuditEventResponse::from));
    }

    private static String currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? "system" : authentication.getName();
    }

    public record AuditEventResponse(Long id, Instant occurredAt, String actor, String action, String flagKey,
            String environmentKey, Map<String, Object> details) {

        static AuditEventResponse from(AuditEvent event) {
            return new AuditEventResponse(event.getId(), event.getOccurredAt(), event.getActor(), event.getAction(),
                    event.getFlagKey(), event.getEnvironmentKey(), event.getDetails());
        }
    }
}
