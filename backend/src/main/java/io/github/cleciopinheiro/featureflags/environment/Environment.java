package io.github.cleciopinheiro.featureflags.environment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "environments")
public class Environment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String key;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "api_key", nullable = false, unique = true, length = 80)
    private String apiKey;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected Environment() {
    }

    public Environment(String key, String name, String apiKey, int sortOrder) {
        this.key = key;
        this.name = name;
        this.apiKey = apiKey;
        this.sortOrder = sortOrder;
    }

    public Long getId() {
        return id;
    }

    public String getKey() {
        return key;
    }

    public String getName() {
        return name;
    }

    public String getApiKey() {
        return apiKey;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }
}
