package colonyloom.minecraft.life;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import colonyloom.core.colony.*;
import colonyloom.minecraft.life.block.ColonyBlockEntity;

public final class ColonyGrowth {
    public static boolean contains(Territory area,ColonySites.Box box) {
        return box.minX()>=area.minX() && box.maxX()<=area.maxX() && box.minZ()>=area.minZ() && box.maxZ()<=area.maxZ();
    }
    static Territory expanded(Territory old,int amount) {
        int dx=Math.clamp((128-(old.maxX()-old.minX()+1))/2,0,amount);
        int dz=Math.clamp((128-(old.maxZ()-old.minZ()+1))/2,0,amount);
        return new Territory(old.dimension(),old.minX()-dx,old.minZ()-dz,old.maxX()+dx,old.maxZ()+dz);
    }
    static void complete(MinecraftLifeService service,ServerLevel level,ColonyBlockEntity hut) {
        var registry=service.registry();
        var c=registry.colony(hut.colony());
        if (c==null || !c.available()) return;
        var realms=Realms.of(level);
        var data=realms.state(c.colonyId());
        var lots=data.getLongArray("growthLots");
        long key=hut.origin().asLong();
        if (lots.length>=64 || Arrays.stream(lots).anyMatch(p->p==key)) return;
        for (int d=3;d>=1;d--) {
            var next=expanded(c.territory(),d);
            if (next.equals(c.territory())) return;
            if (!level.getWorldBorder().isWithinBounds(new BlockPos(next.minX(),0,next.minZ()))
                    || !level.getWorldBorder().isWithinBounds(new BlockPos(next.maxX(),0,next.maxZ()))
                    || Ruins.of(level).intersects(next)
                    || registry.colonies().stream().anyMatch(other->!c.colonyId().equals(other.colonyId()) && next.overlaps(other.territory()))) continue;
            registry.beforeMutation();
            registry.updateColony(new ColonyRuntime(c.colonyId(),c.name(),next,c.ownerId(),c.members(),
                    c.revision()+1,c.authorityRevision()+1,false,null,c.contentBlocked()));
            long[] changed=Arrays.copyOf(lots,lots.length+1);
            changed[lots.length]=key;
            data.putLongArray("growthLots",changed);
            realms.setDirty();
            return;
        }
    }
}
