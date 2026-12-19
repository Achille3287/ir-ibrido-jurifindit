package it.tesi.ir.eval;

import it.tesi.ir.model.Hit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Valutazione binaria; AP@k normalizzata con min(numero rilevanti, k). */
public final class Metrics {
    private Metrics() {}

    public record Scores(double recall, double reciprocalRank, double averagePrecision, double ndcg) {
        public static Scores zero() { return new Scores(0,0,0,0); }
    }

    public static Scores atK(List<Hit> hits, Set<String> relevant, int k) {
        if (k <= 0) throw new IllegalArgumentException("k deve essere positivo");
        if (relevant.isEmpty()) return Scores.zero();
        Set<String> seen = new HashSet<>();
        int matched = 0;
        double rr = 0, ap = 0, dcg = 0;
        for (int i = 0; i < Math.min(k, hits.size()); i++) {
            String id = hits.get(i).id();
            if (!seen.add(id)) continue;
            if (!relevant.contains(id)) continue;
            matched++;
            int rank = i + 1;
            if (rr == 0) rr = 1.0 / rank;
            ap += (double) matched / rank;
            dcg += 1.0 / log2(rank + 1);
        }
        int ideal = Math.min(k, relevant.size());
        double idealDcg = 0;
        for (int i = 1; i <= ideal; i++) idealDcg += 1.0 / log2(i + 1);
        return new Scores(
                (double) matched / relevant.size(),
                rr,
                ap / ideal,
                idealDcg == 0 ? 0 : dcg / idealDcg
        );
    }

    private static double log2(double x) { return Math.log(x) / Math.log(2.0); }
}
