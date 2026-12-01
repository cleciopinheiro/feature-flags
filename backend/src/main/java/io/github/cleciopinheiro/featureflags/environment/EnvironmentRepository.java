package io.github.cleciopinheiro.featureflags.environment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnvironmentRepository extends JpaRepository<Environment, Long> {

    List<Environment> findAllByOrderBySortOrderAsc();

    Optional<Environment> findByKey(String key);

    Optional<Environment> findByApiKey(String apiKey);
}
