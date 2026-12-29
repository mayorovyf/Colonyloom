package colonyloom.minecraft.life;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResearchTreeTest {
    @Test void catalogHasExactly700NamedProjects() {
        var all=ResearchTree.ALL;
        assertEquals(700,all.size());
        assertEquals(700,all.stream().map(ResearchTree.Node::name).distinct().count());
        assertEquals(28,all.stream().map(ResearchTree.Node::branch).distinct().count());
        assertEquals(5,all.stream().map(ResearchTree.Node::facility).distinct().count());
        for (var n:all) {
            assertTrue(n.seconds()>0 && n.quantity()>0 && !n.effect().isBlank());
            assertEquals(n,all.get(n.id()));
            for (var p:n.needs()) assertTrue(all.get(p).stage()<n.stage());
        }
    }

    @Test void everyProjectCanBePlannedFromZeroAndRestored() {
        var b=new Science.Book();
        for (int i=699;i>=0;i--) ResearchTree.plan(i,b.complete,b.queue);
        assertEquals(700,b.queue.size());
        int first=b.queue.getFirst();
        assertFalse(b.advance(first,100));
        var loaded=Science.Book.read(b.write());
        assertEquals(100,loaded.progress[first]);
        assertEquals(List.copyOf(b.queue),List.copyOf(loaded.queue));
        for (int n:List.copyOf(loaded.queue)) {
            assertEquals(n,loaded.queue.getFirst());
            assertTrue(loaded.advance(n,ResearchTree.ALL.get(n).seconds()*100));
            assertFalse(loaded.advance(n,100));
        }
        loaded=Science.Book.read(loaded.write());
        assertEquals(700,loaded.complete.cardinality());
        assertTrue(loaded.queue.isEmpty());
        for (int d=0;d<28;d++) for (int t=0;t<5;t++) assertEquals(5,loaded.rank(d,t));
    }

    @Test void queueIsIdempotentAndDoesNotSkipOtherBranches() {
        var b=new Science.Book();
        assertFalse(b.advance(699,99999));
        ResearchTree.plan(699,b.complete,b.queue);
        assertTrue(b.queue.stream().anyMatch(i->i/25!=27));
        int size=b.queue.size();
        ResearchTree.plan(699,b.complete,b.queue);
        assertEquals(size,b.queue.size());
        assertEquals(699,b.queue.getLast());
    }

    @Test void productionChecksConditionsIndependently() {
        assertEquals(0,ResearchTree.active(0,true,true,5));
        assertEquals(1,ResearchTree.active(5,false,false,1));
        assertEquals(3,ResearchTree.active(3,true,true,1));
        assertEquals(5,ResearchTree.active(5,true,true,3));
    }
}
