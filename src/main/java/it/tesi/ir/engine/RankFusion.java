package it.tesi.ir.engine;

import it.tesi.ir.model.Hit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reciprocal Rank Fusion: score(d) = sum 1/(k + rank(d)). */
public final class RankFusion {
    private RankFusion() {}

    public static List<Hit> rrf(List<Hit> lexical, List<Hit> semantic, int k, int topK) {
        if (k <= 0 || topK <= 0) throw new IllegalArgumentException("k e topK devono essere positivi");
        Map<String, Double> values = new HashMap<>();
        accumulate(values, lexical, k);
        accumulate(values, semantic, k);
        List<Hit> result = new ArrayList<>();
        values.forEach((id, score) -> result.add(new Hit(id, score)));
        result.sort(Comparator.comparingDouble(Hit::score).reversed().thenComparing(Hit::id));
        return result.subList(0, Math.min(topK, result.size()));
    }

    private static void accumulate(Map<String, Double> scores, List<Hit> ranking, int k) {
        for (int i = 0; i < ranking.size(); i++) {
            String id = ranking.get(i).id();
            scores.merge(id, 1.0 / (k + i + 1), Double::sum);
        }
    }
}
