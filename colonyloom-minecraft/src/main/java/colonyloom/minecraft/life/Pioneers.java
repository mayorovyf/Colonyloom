package colonyloom.minecraft.life;

import colonyloom.core.colony.ColonyRuntime;
import colonyloom.core.life.content.Sex;
import colonyloom.minecraft.life.block.ColonyBlock;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import java.util.UUID;

final class Pioneers {
    static final int INTERVAL=1200;
    static Sex sex(int i) { return i==1 ? Sex.FEMALE : Sex.MALE; }
    static int schedule(ServerLevel level,UUID id,int requested) {
        Realms realms=Realms.of(level);
        CompoundTag tag=realms.state(id);
        int size=Math.clamp(requested,0,3);
        tag.putInt("pioneers",size);
        tag.putLong("nextPioneer",level.getGameTime()+INTERVAL);
        realms.setDirty();
        return size;
    }
    static boolean pending(CompoundTag tag) { return tag.getInt("arrived")<tag.getInt("pioneers"); }
    static void advance(CompoundTag tag,long now,boolean success) {
        if (success) tag.putInt("arrived",tag.getInt("arrived")+1);
        tag.putLong("nextPioneer", now+(success?INTERVAL:100));
    }
    static boolean tick(MinecraftLifeService service,ServerLevel level,ColonyRuntime colony,ColonyBlockEntity hall) {
        Realms realms=Realms.of(level);
        CompoundTag tag=realms.state(colony.colonyId());
        if (!pending(tag)) return false;
        long now=level.getGameTime();
        if (now<tag.getLong("nextPioneer")) return true;
        Direction front=hall.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING);
        BlockPos spot=find(level,colony,hall.origin(),front);
        UUID id=spot==null?null:LifeCitizens.create(service.server(),level,colony.colonyId(),spot).citizenId();
        int i=tag.getInt("arrived");
        advance(tag,now,id!=null);
        realms.setDirty();
        if (id!=null) service.pioneer(id,sex(i),ColonySites.stand(level,hall.origin(),front));
        return true;
    }
    private static BlockPos find(ServerLevel level,ColonyRuntime colony,BlockPos origin,Direction front) {
        var t=colony.territory();
        for (int r=14;r>=3;r--) for (Direction side:new Direction[]{front,front.getClockWise(),front.getCounterClockWise()})
            for (int dy:new int[]{0,1,-1,2,-2}) {
                BlockPos p=origin.relative(side,r).above(dy);
                if (p.getX()<t.minX() || p.getX()>t.maxX() || p.getZ()<t.minZ() || p.getZ()>t.maxZ()
                        || !level.isPositionEntityTicking(p) || !ColonyFounding.standable(level,p)
                        || !level.isEmptyBlock(p.above()) || !level.getWorldBorder().isWithinBounds(p)) continue;
                if (!level.isEmptyBlock(p) && !level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.SHORT_GRASS)) continue;
                var floor=level.getBlockState(p.below());
                if (floor.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || floor.is(net.minecraft.world.level.block.Blocks.CACTUS)) continue;
                AABB box=new AABB(p).expandTowards(0,1,0);
                if (level.noCollision(box) && level.getEntities(null,box).isEmpty()) return p;
            }
        return null;
    }
}
