package colonyloom.minecraft.life;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ResearchSnapshotTest {
    @Test void everyDependencyCanBeFollowedInBothDirections() {
        int count=0;
        for (var n:ResearchTree.ALL) {
            for (int id:n.needs()) assertTrue(ResearchTree.NEXT.get(id).contains(n.id()));
            for (int next:ResearchTree.NEXT.get(n.id())) {
                assertTrue(ResearchTree.ALL.get(next).needs().contains(n.id()));
                count++;
            }
        }
        assertEquals(840,count);
    }
    @Test void allProjectsRoundTripInOrder() {
        var queue=new LinkedHashSet<Integer>();
        for (int i=699;i>=0;i--) ResearchTree.plan(i,new BitSet(),queue);
        var lines=ResearchSnapshot.encode(new BitSet(),new int[700],queue,"");
        var copy=ResearchSnapshot.read(lines);
        assertEquals(700,copy.queue().size());
        assertEquals(List.copyOf(queue),List.copyOf(copy.queue()));
    }
    @Test void paymentAndCompletionRemainDistinct() {
        var complete=new BitSet();
        var progress=new int[700];
        for (int i=0;i<700;i+=2) {complete.set(i);progress[i+1]=ResearchTree.ALL.get(i+1).seconds()*42;}
        var lines=ResearchSnapshot.encode(complete,progress,new LinkedHashSet<>(List.of(699)),"working");
        var copy=ResearchSnapshot.read(lines);
        assertEquals(42,lines.getLast().bar());
        assertEquals(complete,copy.complete());
        assertEquals(350,copy.paid().cardinality());
        assertFalse(copy.paid().intersects(complete));
    }
    @Test void returnToSameBuildingFromHallOrLaboratory() {
        for (var prefix:List.of("","hut:17:-123456789:")) {
            assertEquals(prefix+"back",ResearchSnapshot.route(prefix+"sci:all")+"back");
            assertEquals(prefix+"sci:add:699",ResearchSnapshot.route(prefix+"sci:all")+"sci:add:699");
        }
    }
}
