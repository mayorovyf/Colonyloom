package colonyloom.minecraft.life;

import colonyloom.core.life.structure.BuildPlan;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import java.util.List;
import net.minecraft.core.BlockPos;
import static colonyloom.minecraft.life.block.ColonyBlockKind.*;

final class VillageLayout {
    // All four entrances face the street. The control blocks occupy the same
    // local coordinates as buildings placed with a wand.
    record Lot(ColonyBlockKind kind,int x,int z,int turns) {
        BuildPlan plan() { return kind.plan(); }
        int worldX(int dx,int dz) { return x+BuildPlan.rotateX(dx,dz,turns); }
        int worldZ(int dx,int dz) { return z+BuildPlan.rotateZ(dx,dz,turns); }
    }
    static final List<Lot> LOTS=List.of(
        new Lot(TOWN_HALL,-6,-2,2),new Lot(RESIDENCE,8,-2,2),
        new Lot(WAREHOUSE,-8,2,0),new Lot(BUILDER_HUT,6,2,0));
    static final List<Integer> ARRIVALS=List.of(0,-3,3,-6,6);
    static List<BlockPos> startingSites(BlockPos spawn,long seed) {
        int x=Math.floorDiv(spawn.getX()+8,16)*16;
        int z=Math.floorDiv(spawn.getZ()+8,16)*16;
        var sites=new java.util.ArrayList<BlockPos>();
        for (int direction=0;direction<4;direction++) {
            int side=(direction+(int)seed)&3;
            sites.add(new BlockPos(x+(side==0?128:side==2?-128:0),0,z+(side==1?128:side==3?-128:0)));
        }
        return List.copyOf(sites);
    }
    static boolean road(int x,int z) {
        return Math.abs(x)<=10 && Math.abs(z)<=1 || Math.abs(z)==2 && Math.abs(Math.abs(x)-7)<=1;
    }
}
