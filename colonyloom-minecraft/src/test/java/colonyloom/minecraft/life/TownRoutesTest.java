package colonyloom.minecraft.life;

import colonyloom.core.colony.Territory;
import colonyloom.core.config.SimulationLimits;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TownRoutesTest {
    @Test void chunkHandoffResumesOldActivitiesWithBoundedWork() {
        var queue=new LifeMotion.MotionRetry();
        var pending=new java.util.HashSet<java.util.UUID>();
        for (int i=0;i<41;i++) queue.pause(new java.util.UUID(0,i),200);
        var cancelled=new java.util.UUID(0,7);
        queue.cancel(cancelled);
        queue.pause(new java.util.UUID(0,2),209);
        queue.poll(209,pending);
        assertTrue(pending.isEmpty());
        queue.poll(210,pending);
        assertEquals(32,pending.size());
        queue.poll(211,pending);
        assertEquals(40,pending.size());
        assertFalse(pending.contains(cancelled));
        pending.clear();
        queue.poll(250,pending);
        assertTrue(pending.isEmpty());
    }

    @Test void civilianLegsAreLocalAndPreserveShortTargets() {
        var start=new BlockPos(-50,72,-10);
        var far=new BlockPos(70,90,150);
        assertEquals(new BlockPos(-38,72,6),TownRoutes.leg(start,far,20));
        assertEquals(start,TownRoutes.leg(start,start,20));
        assertEquals(start.north(6),TownRoutes.leg(start,start.north(6),20));
        for (int id=0;id<100;id++) assertTrue(Math.abs(LifeMotion.pace(id,1)-1)<.05);
    }

    @Test void sectorsCoverAllSidesAndWrapAtNegativeCoordinates() {
        for (int width : new int[]{16,96,128}) {
            var zone=new Territory("minecraft:overworld",-118,23,-119+width,22+width);
            var positions=new HashSet<BlockPos>();
            for (int i=0;i<16;i++) {
                var p=TownRoutes.edge(zone,i,75);
                int nearest=Math.min(Math.min(p.getX()-zone.minX(),zone.maxX()-p.getX()),
                        Math.min(p.getZ()-zone.minZ(),zone.maxZ()-p.getZ()));
                assertEquals(Math.min(4,(width-1)/6),nearest);
                assertEquals(p,TownRoutes.edge(zone,i-16,75));
                assertTrue(positions.add(p));
                assertTrue(p.distManhattan(TownRoutes.edge(zone,i+1,75))<=width/4);
            }
        }
    }

    @Test void largeVillageFitsEvenAcrossChunkSeams() {
        var limits=SimulationLimits.village();
        assertTrue(limits.resource(SimulationLimits.Resource.CHUNK_DEMANDS)>=37*SimulationLimits.MAX_CITIZENS);
        assertTrue(limits.resource(SimulationLimits.Resource.ENTITY_TICKING)>=9*9);
        assertTrue(limits.resource(SimulationLimits.Resource.BLOCK_TICKING)>=11*11);
        assertTrue(limits.resource(SimulationLimits.Resource.LOADED_FOOTPRINT)>=13*13);
    }
}
