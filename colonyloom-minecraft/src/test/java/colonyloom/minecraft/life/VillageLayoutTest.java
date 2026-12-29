package colonyloom.minecraft.life;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import colonyloom.core.life.structure.BuildMaterial;
import static colonyloom.minecraft.life.block.ColonyBlockKind.*;

class VillageLayoutTest {
    record Point(int x,int y,int z) {}
    @Test void generatedStructuresUseRealBlocksAndBothBedHalves() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var built=new HashMap<net.minecraft.core.BlockPos,net.minecraft.world.level.block.state.BlockState>();
        for (var lot:VillageLayout.LOTS) {
            var pos=new net.minecraft.core.BlockPos(lot.x(),70,lot.z());
            int initial=built.size();
            assertTrue(VillageStart.placeDesign(built,lot,pos));
            assertEquals(initial+lot.plan().blocks()+lot.plan().materials(0).getOrDefault(BuildMaterial.BED,0),built.size());
            var marker=ColonySites.controlAt(pos,ColonySites.direction(0,lot.turns()),lot.kind());
            assertFalse(built.containsKey(marker));
            assertTrue(built.containsKey(marker.below()));
        }
        var beds=built.values().stream().filter(state->state.is(net.minecraft.world.level.block.Blocks.RED_BED)).toList();
        assertEquals(8,beds.size());
        assertEquals(4,beds.stream().filter(state->state.getValue(net.minecraft.world.level.block.BedBlock.PART)
                ==net.minecraft.world.level.block.state.properties.BedPart.HEAD).count());
        assertEquals(9,built.values().stream().filter(state->state.is(net.minecraft.world.level.block.Blocks.CHEST)).count());
        assertTrue(built.values().stream().noneMatch(net.minecraft.world.level.block.state.BlockState::isAir));
        assertEquals(2,Collections.frequency(Frontier.KIT,RESIDENCE));
        assertFalse(Frontier.KIT.contains(BUILDER_HUT));
        assertFalse(Frontier.KIT.contains(WAREHOUSE));
    }

    @Test void fourCompleteBuildingsAndClearRoad() {
        var occupied=new HashSet<Point>();
        var plots=new HashSet<Point>();
        assertEquals(Set.of(TOWN_HALL,BUILDER_HUT,WAREHOUSE,RESIDENCE),
                new HashSet<>(VillageLayout.LOTS.stream().map(VillageLayout.Lot::kind).toList()));
        for (var lot:VillageLayout.LOTS) {
            var p=lot.plan();
            for (int x=p.minX();x<=p.maxX();x++) for (int z=p.minZ();z<=p.maxZ();z++) {
                int a=lot.worldX(x,z),b=lot.worldZ(x,z);
                assertTrue(Math.abs(a)<=14 && Math.abs(b)<=13);
                assertTrue(plots.add(new Point(a,0,b)),"Overlapping buildings");
            }
            assertTrue(VillageLayout.road(lot.worldX(1,0),lot.worldZ(1,0)));
            assertTrue(p.blocks()>75);
            assertTrue(p.materials(0).containsKey(BuildMaterial.STAIRS));
            assertTrue(p.materials(0).containsKey(BuildMaterial.CHEST));
            for (var c:p.cells()) {
                if (c.material()==BuildMaterial.CLEAR) continue;
                int x=lot.worldX(c.x(),c.z()),z=lot.worldZ(c.x(),c.z());
                assertTrue(occupied.add(new Point(x,c.y(),z)));
                if (c.y()<=1) assertFalse(VillageLayout.road(x,z));
                if (c.material()==BuildMaterial.BED) {
                    int dir=(c.facing()+lot.turns())%4;
                    assertTrue(occupied.add(new Point(x+new int[]{0,1,0,-1}[dir],0,z+new int[]{-1,0,1,0}[dir])));
                }
            }
            var control=p.control();
            var marker=new Point(lot.worldX(control.x(),control.z()),0,lot.worldZ(control.x(),control.z()));
            assertTrue(occupied.add(marker));
            assertTrue(occupied.contains(new Point(marker.x(),-1,marker.z())));
            assertNull(p.at(1,0,1));
            assertNull(p.at(1,1,1));
        }
        assertEquals(5,new HashSet<>(VillageLayout.ARRIVALS).size());
        for (int x:VillageLayout.ARRIVALS) {
            assertTrue(VillageLayout.road(x,0));
            assertFalse(occupied.contains(new Point(x,0,0)));
        }
        assertEquals(4,RESIDENCE.plan().materials(0).get(BuildMaterial.BED));
        assertEquals(6,WAREHOUSE.plan().materials(0).get(BuildMaterial.CHEST));
    }
}
