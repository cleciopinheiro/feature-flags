package io.github.cleciopinheiro.featureflags.flag;

import io.github.cleciopinheiro.featureflags.environment.Environment;
import io.github.cleciopinheiro.featureflags.evaluation.FlagSnapshot;
import io.github.cleciopinheiro.featureflags.evaluation.TargetingRule;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** How a flag behaves in one environment. */
@Entity
@Table(name = "flag_environment_configs")
public class FlagEnvironmentConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "flag_id", nullable = false, updatable = false)
    private Flag flag;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "environment_id", nullable = false, updatable = false)
    private Environment environment;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "rollout_percentage", nullable = false)
    private int rolloutPercentage = 100;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<TargetingRule> rules = new ArrayList<>();

    /** Optimistic locking: two people editing the same environment cannot overwrite each other. */
    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FlagEnvironmentConfig() {
    }

    FlagEnvironmentConfig(Flag flag, Environment environment, Instant now) {
        this.flag = flag;
        this.environment = environment;
        this.updatedAt = now;
    }

    public void update(boolean enabled, int rolloutPercentage, List<TargetingRule> rules, Instant now) {
        this.enabled = enabled;
        this.rolloutPercentage = rolloutPercentage;
        this.rules = new ArrayList<>(rules);
        this.updatedAt = now;
        flag.touch(now);
    }

    public FlagSnapshot toSnapshot() {
        return new FlagSnapshot(flag.getKey(), enabled, rolloutPercentage, rules);
    }

    public Long getId() {
        return id;
    }

    public Flag getFlag() {
        return flag;
    }

    public Environment getEnvironment() {
        return environment;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getRolloutPercentage() {
        return rolloutPercentage;
    }

    public List<TargetingRule> getRules() {
        return List.copyOf(rules);
    }

    public long getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
