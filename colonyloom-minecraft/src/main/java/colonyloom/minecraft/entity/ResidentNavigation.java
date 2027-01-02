package colonyloom.minecraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

public final class ResidentNavigation extends GroundPathNavigation {
    public ResidentNavigation(Mob actor,Level level) {super(actor,level);}

    public static boolean furniture(BlockState floor) {
        return floor.is(Blocks.CRAFTING_TABLE) || floor.is(Blocks.BOOKSHELF)
                || floor.is(Blocks.CHEST) || floor.is(Blocks.TRAPPED_CHEST) || floor.is(Blocks.BARREL)
                || floor.is(Blocks.FURNACE) || floor.is(Blocks.SMOKER) || floor.is(Blocks.BLAST_FURNACE)
                || floor.is(Blocks.CARTOGRAPHY_TABLE) || floor.is(Blocks.SMITHING_TABLE)
                || floor.is(Blocks.FLETCHING_TABLE) || floor.is(Blocks.STONECUTTER)
                || floor.getBlock() instanceof BedBlock
                || floor.getBlock() instanceof colonyloom.minecraft.life.block.ColonyBlock;
    }

    @Override protected PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator=new WalkNodeEvaluator() {
            @Override public PathType getPathTypeOfMob(PathfindingContext context,int x,int y,int z,Mob mob) {
                var type=super.getPathTypeOfMob(context,x,y,z,mob);
                if (type==PathType.WALKABLE && !context.mobPosition().equals(new BlockPos(x,y,z))
                        && furniture(context.getBlockState(new BlockPos(x,y-1,z)))) return PathType.BLOCKED;
                return type;
            }
        };
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator,maxVisitedNodes);
    }
}
