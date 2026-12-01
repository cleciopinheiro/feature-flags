package io.github.cleciopinheiro.featureflags.flag;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FlagRepository extends JpaRepository<Flag, Long> {

    @EntityGraph(attributePaths = {"configs", "configs.environment"})
    Optional<Flag> findByKey(String key);

    boolean existsByKey(String key);

    @EntityGraph(attributePaths = {"configs", "configs.environment"})
    @Query("""
            select distinct f from Flag f
            where (:includeArchived = true or f.archived = false)
              and (:search is null
                   or lower(f.key) like lower(concat('%', cast(:search as string), '%'))
                   or lower(f.name) like lower(concat('%', cast(:search as string), '%')))
            order by f.key
            """)
    List<Flag> search(@Param("search") String search, @Param("includeArchived") boolean includeArchived);

    /** Everything the evaluator needs for one environment, in a single query. */
    @Query("""
            select c from FlagEnvironmentConfig c
            join fetch c.flag f
            where c.environment.id = :environmentId and f.archived = false
            """)
    List<FlagEnvironmentConfig> findActiveConfigs(@Param("environmentId") Long environmentId);
}
