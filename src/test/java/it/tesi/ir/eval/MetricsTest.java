package it.tesi.ir.eval;

import it.tesi.ir.model.Hit;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class MetricsTest {
    @Test void computesBinaryMetrics() {
        var scores = Metrics.atK(List.of(new Hit("a",1),new Hit("b",0.8),new Hit("c",0.6)),
                Set.of("b","c"),3);
        assertEquals(1.0,scores.recall(),1e-8);
        assertEquals(0.5,scores.reciprocalRank(),1e-8);
        assertEquals((0.5+2.0/3.0)/2.0,scores.averagePrecision(),1e-8);
        assertTrue(scores.ndcg()>0 && scores.ndcg()<1);
    }
    @Test void noRelevantReturnsZeros() {
        assertEquals(0,Metrics.atK(List.of(new Hit("a",1)),Set.of(),5).recall());
    }
}
