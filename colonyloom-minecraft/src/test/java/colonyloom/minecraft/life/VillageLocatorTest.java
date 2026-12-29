package colonyloom.minecraft.life;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VillageLocatorTest {
    @Test void modesStaySeparateAndHandleEmptyWorld() {
        var near=new VillageLocator.Site("N",-40,3,false);
        var far=new VillageLocator.Site("F",600,200,false);
        var old=new VillageLocator.Site("R",1,2,true);
        var sites=List.of(far,old,near);
        assertSame(near,VillageLocator.nearest(sites,0,0,false));
        assertSame(far,VillageLocator.nearest(sites,590,160,false));
        assertSame(old,VillageLocator.nearest(sites,0,0,true));
        assertNull(VillageLocator.nearest(List.of(old),0,0,false));
        assertEquals(7200000000000000L, new VillageLocator.Site("",30000000,30000000,false).distance2(-30000000,-30000000));
    }
    @Test void messageUsesTwoRadii() {
        boolean inside=false;
        int alerts=0;
        for (long d:new long[]{150,128,100,129,127,192,128,193,129,128}) {
            boolean next=VillageLocator.nearby(inside,d*d);
            if (next && !inside) alerts++;
            inside=next;
        }
        assertEquals(2,alerts);
    }
    @Test void compassMatchesMinecraftYawAndWraps() {
        assertEquals(0,VillageLocator.frame(0,0,0));
        assertEquals(1,VillageLocator.frame(0,10,0));
        assertEquals(9,VillageLocator.frame(-5,0,0));
        assertEquals(17,VillageLocator.frame(0,-5,0));
        assertEquals(25,VillageLocator.frame(8,0,0));
        assertEquals(1,VillageLocator.frame(8,0,-90));
        assertEquals(1,VillageLocator.frame(-2,0,810));
    }
    @Test void ruinSelectionIsStableAndVaried() {
        int selected=0;
        for (int i=-100;i<100;i++) {
            int x=i*96+8;
            boolean pick=Ruins.candidate(88,x,8);
            assertEquals(pick,Ruins.candidate(88,x,8));
            if (pick) selected++;
        }
        assertTrue(selected>10 && selected<75);
    }
}
