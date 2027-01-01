package colonyloom.minecraft.life.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import colonyloom.minecraft.entity.CitizenEntity;

/** A temporary climbing aid. A scheduled tick also survives chunk unload or cancelled orders. */
public final class BuilderRig extends Block {
    public BuilderRig(Properties properties) {super(properties);}
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        if (level.getBlockState(pos.above()).is(this) || !level.getEntitiesOfClass(CitizenEntity.class,new AABB(pos).inflate(0.6,1,0.6)).isEmpty()) {
            level.scheduleTick(pos,this,20);
        } else level.removeBlock(pos,false);
    }
}
