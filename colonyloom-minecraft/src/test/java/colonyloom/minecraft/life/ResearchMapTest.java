package colonyloom.minecraft.life;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static colonyloom.minecraft.life.ResearchMap.*;
import static colonyloom.minecraft.life.ResearchTree.*;

class ResearchMapTest {
    @Test void allCardsCanBeReachedAndGapsDoNotActivateThem() {
        var seen=new HashSet<Integer>();
        for (Node node:ALL) {
            int x=left(node.stage()),y=top(node.discipline(),node.track());
            assertEquals(node.id(),pick(x,y));
            assertEquals(node.id(),pick(x+CARD_W-1,y+CARD_H-1));
            assertEquals(-1,pick(x-1,y));
            assertEquals(-1,pick(x,y-1));
            assertTrue(seen.add(pick(x+CARD_W/2,y+CARD_H/2)));
        }
        assertEquals(700,seen.size());
        for (int[] p:List.of(new int[]{-1,15},new int[]{WIDTH,0},new int[]{0,HEIGHT},new int[]{15,-1}))
            assertEquals(-1,pick(p[0],p[1]));
    }

    @Test void drawingCoversAllCardsAndCrossLinks() {
        Set<String> names=new HashSet<>();
        Paper canvas=new Paper() {
            public void label(String s,int x,int y,int w,int color) {names.add(s);}
            public void icon(int kind,int x,int y) {assertTrue(kind>=0 && kind<33);}
            public void fill(int x,int y,int w,int h,int color) {
                assertTrue(x>=0 && y>=0 && w>=0 && h>=0 && x+w<=WIDTH && y+h<=HEIGHT);
            }
        };
        ResearchMap.paint(canvas,-10,45,new BitSet(),Set.of(1,2),1,new int[700],2,5,3);
        for (var n:ALL) assertTrue(names.contains(n.name()));
        assertEquals(140,ALL.stream().filter(n->outside(n)>=0).count());
        for (var n:ALL) if (outside(n)>=0) {
            assertNotEquals(n.discipline(),ALL.get(outside(n)).discipline());
            assertTrue(n.needs().contains(outside(n)));
        }
    }

    @Test void everyPlannedPathCanEarnEnoughXpWithoutUnrelatedResearch() {
        for (var n:ALL) {
            var queue=new LinkedHashSet<Integer>();
            var earned=new BitSet();
            plan(n.id(),earned,queue);
            for (int id:queue) {
                assertTrue(level(xp(earned))>ALL.get(id).stage(),"Insufficient XP for "+id);
                earned.set(id);
            }
        }
    }

    @Test void scienceAndSpecialisationSurviveReloadWithoutDoubleReward() {
        var book=new Science.Book();
        for (int i=0;i<5;i++) {
            assertEquals(i+1,level(xp(book.complete)));
            book.advance(i,500000);
            int after=xp(book.complete);
            assertFalse(book.advance(i,500000));
            assertEquals(after,xp(book.complete));
        }
        // The last technology can have an external prerequisite.
        book.complete.set(0,25);
        var copy=Science.Book.read(book.write());
        assertEquals(750,xp(copy.complete));
        assertEquals(5,level(xp(copy.complete)));
        assertEquals(5,mastery(copy.complete,0));
        assertEquals(40,bonus(copy.complete,0));
        assertEquals(20,bonus(copy.complete,1));
    }

    @Test void removalPreservesPaymentAndIndependentChains() {
        var b=new Science.Book();
        plan(4,b.complete,b.queue);plan(25,b.complete,b.queue);
        b.progress[0]=750;
        assertTrue(b.remove(0)>=5);
        assertFalse(b.queue.contains(4));
        assertTrue(b.queue.contains(25));
        assertEquals(750,b.progress[0]);
        b.prioritize(4);
        assertEquals(0,b.queue.getFirst());
        assertEquals(25,b.queue.getLast());
        var completed=new BitSet();
        for (int id:b.queue) {
            assertTrue(ALL.get(id).needs().stream().allMatch(completed::get));
            completed.set(id);
        }
    }

    @Test void pausedOrderCannotAdvanceAndDetailsAreBounded() {
        var b=new Science.Book();
        plan(699,b.complete,b.queue);
        int id=b.queue.getFirst();
        b.paused=true; b.progress[id]=ALL.get(id).seconds()*42;
        var copy=Science.Book.read(b.write());
        assertTrue(copy.paused);
        assertFalse(copy.advance(id,999999));
        assertEquals(b.progress[id],copy.progress[id]);
        var lines=new ArrayList<>(ResearchSnapshot.encode(copy.complete,copy.progress,copy.queue,"На паузе"));
        int[] staff={0,-1,1,3,5},stock={1,0,234,64,1000};
        lines.addAll(ResearchSnapshot.details(copy.paused,copy.progress,staff,stock));
        var packet=ResearchSnapshot.details(lines);
        assertEquals(8,lines.size());assertEquals(42,packet.progress()[id]);
        assertArrayEquals(stock,packet.stock());assertArrayEquals(staff,packet.facilities());
        assertTrue(packet.paused());
        assertEquals(copy.queue,ResearchSnapshot.read(lines).queue());
    }

    @Test void cardStatesChangeOnQueueAndCompletion() {
        var complete=new BitSet();
        var queue=new LinkedHashSet<Integer>();
        assertEquals(State.AVAILABLE,state(ALL.get(0),complete,queue,-1));
        assertEquals(State.LOCKED,state(ALL.get(1),complete,queue,-1));
        plan(1,complete,queue);
        assertEquals(State.RUNNING,state(ALL.get(0),complete,queue,0));
        assertEquals(State.QUEUED,state(ALL.get(1),complete,queue,0));
        complete.set(0);
        assertEquals(State.DONE,state(ALL.get(0),complete,queue,0));
    }

    @Test void caravanAndWarehouseCannotFillTheConstructionBar() {
        for (int count:List.of(3,16,25,27,4,1)) {
            var bill=new SiteBill(0,count,1000,1000,false);
            var parsed=SiteBill.read(bill.line("material"));
            assertEquals(bill,parsed);
            assertEquals(0,bill.percent());assertEquals(0,bill.line("test").bar());
            assertEquals(count,bill.remaining());assertEquals(0,bill.shortage());
        }
        var half=new SiteBill(8,16,3,2,false);
        assertEquals(50,half.percent());assertEquals(5,half.shortage());
        assertEquals(100,new SiteBill(16,16,0,0,false).percent());
        assertEquals(0,new SiteBill(0,16,0,0,true).percent());
        assertNull(SiteBill.read(new colonyloom.minecraft.life.net.LifePayloads.Line("legacy","3 / 3",100)));
    }
}
