package it.tesi.ir.engine;

import it.tesi.ir.model.Hit;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RankFusionTest {
    @Test void documentInBothListsRanksFirst() {
        var result = RankFusion.rrf(
                List.of(new Hit("a",5), new Hit("b",3)),
                List.of(new Hit("b",0.8), new Hit("c",0.6)), 60, 10);
        assertEquals("b",result.getFirst().id());
        assertEquals(3,result.size());
    }
    @Test void preventsInvalidK() {
        assertThrows(IllegalArgumentException.class,
                () -> RankFusion.rrf(List.of(),List.of(),0,10));
    }
}
