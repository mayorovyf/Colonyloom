package colonyloom.minecraft.life;

import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

final class WarehouseChests {
    private WarehouseChests() {}

    static void pair(Map<BlockPos,BlockState> blocks) {
        // Vegetation removal can insert floor coordinates out of order before the design is applied.
        var positions=blocks.entrySet().stream().filter(e->e.getValue().getBlock() instanceof ChestBlock)
                .map(Map.Entry::getKey).sorted().toList();
        for (var pos:positions) {
            var entry=Map.entry(pos,blocks.get(pos));
            var a = entry.getValue();
            if (!(a.getBlock() instanceof ChestBlock) || a.getValue(ChestBlock.TYPE) != ChestType.SINGLE) continue;
            var left = a.setValue(ChestBlock.TYPE,ChestType.LEFT);
            BlockPos neighbor = entry.getKey().relative(ChestBlock.getConnectedDirection(left));
            var b = blocks.get(neighbor);
            if (b == null || b.getBlock()!=a.getBlock() || b.getValue(ChestBlock.TYPE)!=ChestType.SINGLE
                    || b.getValue(ChestBlock.FACING)!=a.getValue(ChestBlock.FACING)) continue;
            blocks.put(pos,left);
            blocks.put(neighbor,b.setValue(ChestBlock.TYPE,ChestType.RIGHT));
        }
    }

    // Only the six planned positions. Keep both existing block entities and their contents.
    static void join(ServerLevel level,BlockPos origin,int turns) {
        var row = new LinkedHashMap<BlockPos,BlockState>();
        for (var cell:ColonyBlockKind.WAREHOUSE.plan().cells()) {
            if (cell.material()!=BuildMaterial.CHEST) continue;
            var p=ColonySites.world(origin,turns,cell.x(),cell.y(),cell.z());
            if (!level.isLoaded(p)) return;
            var state=level.getBlockState(p);
            if (!state.is(Blocks.CHEST) || state.getValue(ChestBlock.FACING)!=ColonySites.direction(cell.facing(),turns)) return;
            row.put(p,state);
        }
        pair(row);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (var e:row.entrySet()) {
            var state=e.getValue();
            if (state.getValue(ChestBlock.TYPE)!=ChestType.LEFT || state==level.getBlockState(e.getKey())) continue;
            var other=e.getKey().relative(ChestBlock.getConnectedDirection(state));
            var previous=level.getBlockState(e.getKey());
            if (!level.setBlock(e.getKey(),state,flags)) continue;
            if (!level.setBlock(other,row.get(other),flags)) level.setBlock(e.getKey(),previous,flags);
        }
    }
}
