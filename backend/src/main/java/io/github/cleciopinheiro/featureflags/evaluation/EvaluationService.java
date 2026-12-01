package io.github.cleciopinheiro.featureflags.evaluation;

import io.github.cleciopinheiro.featureflags.environment.Environment;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;

@Service
public class EvaluationService {

    private final FlagSnapshotStore store;

    public EvaluationService(FlagSnapshotStore store) {
        this.store = store;
    }

    public EvaluationResult evaluate(Environment environment, String flagKey, EvaluationContext context) {
        FlagSnapshot flag = store.forEnvironment(environment.getId()).get(flagKey);
        return FlagEvaluator.evaluate(flagKey, flag, context);
    }

    /** Evaluates every active flag; this is what an SDK calls on start-up to warm its local cache. */
    public Map<String, EvaluationResult> evaluateAll(Environment environment, EvaluationContext context) {
        Map<String, EvaluationResult> results = new TreeMap<>();
        store.forEnvironment(environment.getId())
                .forEach((key, flag) -> results.put(key, FlagEvaluator.evaluate(key, flag, context)));
        return results;
    }
}
