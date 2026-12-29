package colonyloom.core.life.work;

import static org.junit.jupiter.api.Assertions.assertEquals;

import colonyloom.core.life.work.HerdPlan.Act;
import org.junit.jupiter.api.Test;

final class HerdPlanTest {
    @Test void penSizeSetsTheHerd() {
        assertEquals(16, HerdPlan.cap(33));
        assertEquals(4, HerdPlan.cap(9));
        assertEquals(2, HerdPlan.cap(1));
        assertEquals(24, HerdPlan.cap(500));
        assertEquals(14, HerdPlan.keep(16));
        assertEquals(2, HerdPlan.keep(4));
        assertEquals(2, HerdPlan.keep(2));
    }

    @Test void theHerdGrowsToTheCapAndTheSurplusGoesToTheButcher() {
        assertEquals(Act.BREED, HerdPlan.decide(2, 0, 2, 16));
        assertEquals(Act.WAIT, HerdPlan.decide(2, 0, 1, 16), "a pair must be ready");
        assertEquals(Act.WAIT, HerdPlan.decide(1, 0, 1, 16), "one animal cannot breed");
        assertEquals(Act.WAIT, HerdPlan.decide(14, 2, 4, 16), "the young are growing");
        assertEquals(Act.CULL, HerdPlan.decide(16, 0, 6, 16), "a full pen of grown animals feeds the colony");
        assertEquals(Act.BREED, HerdPlan.decide(14, 0, 6, 16));
        assertEquals(Act.CULL, HerdPlan.decide(20, 0, 0, 16), "more than the pen holds");
        assertEquals(Act.CULL, HerdPlan.decide(4, 0, 2, 4));
        assertEquals(Act.BREED, HerdPlan.decide(2, 0, 2, 4));
        assertEquals(Act.WAIT, HerdPlan.decide(2, 0, 2, 2), "the smallest pen only keeps its pair");
    }
}
