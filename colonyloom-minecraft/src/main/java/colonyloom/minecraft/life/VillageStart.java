package colonyloom.minecraft.life;

import colonyloom.core.colony.ColonyRuntime;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.core.scheduler.AdmissionLedger;
import colonyloom.minecraft.life.block.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import java.util.*;
import static net.minecraft.world.level.block.Blocks.*;

final class VillageStart {
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private final ServerLevel level;
    private final BlockPos center;
    private final Map<BlockPos,BlockState> changes=new LinkedHashMap<>();
    private final Map<BlockPos,BlockState> original=new LinkedHashMap<>();
    private final Map<VillageLayout.Lot,BlockPos> controls=new LinkedHashMap<>();
    private final Set<BlockPos> columns=new HashSet<>();

    VillageStart(ServerLevel level,BlockPos center) {
        this.level=level;
        this.center=center;
    }

    private static boolean soil(BlockState state) {
        return state.is(GRASS_BLOCK) || state.is(DIRT) || state.is(COARSE_DIRT) || state.is(PODZOL)
                || state.is(SAND) || state.is(RED_SAND);
    }
    private static boolean vegetation(BlockState state) {
        return state.isAir() || state.is(SHORT_GRASS) || state.is(TALL_GRASS) || state.is(FERN)
                || state.is(LARGE_FERN) || state.is(SNOW) || state.is(BlockTags.SMALL_FLOWERS);
    }

    private boolean prepareColumn(BlockPos base,int height,boolean road) {
        if (!columns.add(base)) return true;
        if (!level.isLoaded(base) || level.isOutsideBuildHeight(base.above(height))
                || level.isOutsideBuildHeight(base.below(3))) return false;
        int offset=level.getHeight(Heightmap.Types.MOTION_BLOCKING,base.getX(),base.getZ())-base.getY();
        if (offset>2 || offset< -3 || !soil(level.getBlockState(base.above(offset-1)))) return false;
        // Never excavate through builds, trees, water or block entities.
        for (int dy=Math.min(offset,-1);dy<=height;dy++) {
            BlockPos p=base.above(dy);
            var state=level.getBlockState(p);
            if (state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
            if (dy<offset ? !soil(state) : !vegetation(state)) return false;
            if (dy< -1) changes.put(p,DIRT.defaultBlockState());
            else if (dy==-1) {
                int z=Math.abs(base.getZ()-center.getZ());
                Block top=!road?GRASS_BLOCK:z==0?COARSE_DIRT:z==2?COBBLESTONE:DIRT_PATH;
                changes.put(p,top.defaultBlockState());
            }
            else if (!state.isAir()) changes.put(p,AIR.defaultBlockState());
        }
        return true;
    }

    boolean prepare() {
        for (int x=-10;x<=10;x++) for (int z=-2;z<=2;z++) if (VillageLayout.road(x,z)
                && !prepareColumn(center.offset(x,0,z),4,true)) return false;
        for (var lot:VillageLayout.LOTS) {
            var plan=lot.plan();
            BlockPos origin=center.offset(lot.x(),0,lot.z());
            var facing=ColonySites.direction(0,lot.turns());
            var box=ColonySites.box(origin,lot.turns(),plan,0);
            for (int x=box.minX();x<=box.maxX();x++) for (int z=box.minZ();z<=box.maxZ();z++) {
                if (!prepareColumn(new BlockPos(x,center.getY(),z),plan.maxY()+1,false)) return false;
            }
            if (!placeDesign(changes,lot,origin)) return false;
            BlockPos marker=ColonySites.controlAt(origin,facing,lot.kind());
            var block=ColonyBlocks.block(lot.kind());
            if (block==null || changes.containsKey(marker) && !changes.get(marker).isAir()) return false;
            changes.put(marker,block.defaultBlockState().setValue(ColonyBlock.teen_pro_YT_FACING,facing));
            controls.put(lot,marker);
        }
        for (var p:changes.keySet()) if (!level.isLoaded(p) || level.getBlockEntity(p)!=null) return false;
        for (int dx:VillageLayout.ARRIVALS) {
            BlockPos feet=center.offset(dx,0,0);
            if (!level.getEntities(null,new AABB(feet).expandTowards(0,1,0)).isEmpty()) return false;
        }
        for (var entity:level.getEntities(null,new AABB(center).inflate(14,10,13))) {
            if (!(entity instanceof net.minecraft.world.entity.LivingEntity)) continue;
            AABB bounds=entity.getBoundingBox();
            for (var pos:BlockPos.betweenClosed(BlockPos.containing(bounds.minX,bounds.minY,bounds.minZ),
                    BlockPos.containing(bounds.maxX,bounds.maxY,bounds.maxZ))) {
                var next=changes.get(pos);
                if (next!=null && !next.isAir()) return false;
            }
        }
        return true;
    }

    static boolean placeDesign(Map<BlockPos,BlockState> changes,VillageLayout.Lot lot,BlockPos origin) {
        for (var cell:lot.plan().cells()) {
            var material=cell.material();
            if (material==BuildMaterial.CLEAR) continue;
            BlockPos pos=ColonySites.world(origin,lot.turns(),cell.x(),cell.y(),cell.z());
            Direction direction=ColonySites.direction(cell.facing(),lot.turns());
            var state=ColonyMaterials.state(new ItemStack(ColonyMaterials.free(material)),direction);
            if (state==null) return false;
            if (material==BuildMaterial.BED) {
                state=state.setValue(BedBlock.PART,BedPart.FOOT);
                changes.put(pos.relative(direction),state.setValue(BedBlock.PART,BedPart.HEAD));
            }
            changes.put(pos,state);
        }
        return true;
    }

    private boolean apply(ColonyRuntime colony) {
        for (var entry:changes.entrySet()) {
            var pos=entry.getKey();
            var old=level.getBlockState(pos);
            if (old.equals(entry.getValue())) continue;
            original.put(pos,old);
            if (!level.setBlock(pos,entry.getValue(),FLAGS)) return false;
        }
        for (var entry:changes.entrySet()) {
            var state=entry.getValue();
            var pos=entry.getKey();
            if (!level.getBlockState(pos).equals(state)) return false;
            if (state.getBlock() instanceof StairBlock) {
                var joined=Block.updateFromNeighbourShapes(state,level,pos);
                if (!state.equals(joined) && !level.setBlock(pos,joined,FLAGS)) return false;
            }
        }
        for (var entry:controls.entrySet()) {
            var lot=entry.getKey();
            if (!(level.getBlockEntity(entry.getValue()) instanceof ColonyBlockEntity hut)) return false;
            hut.anchor(center.offset(lot.x(),0,lot.z()));
            hut.colony(colony.colonyId());
            hut.progress(lot.plan().size());
            hut.stage(ColonyBlockEntity.teen_pro_YT_DONE);
            if (lot.kind()==ColonyBlockKind.TOWN_HALL) Frontier.equip(hut.caravan());
        }
        return true;
    }

    boolean install(MinecraftLifeService service,ColonyRuntime colony) {
        boolean committed=false;
        try {
            service.registry().beforeMutation();
            if (!apply(colony)) return false;
            service.registry().addColony(colony);
            committed=true;
            return true;
        } catch (AdmissionLedger.AdmissionException full) {
            return false;
        } finally {
            if (!committed) for (var p:new ArrayList<>(original.keySet()).reversed())
                level.setBlock(p,original.get(p),FLAGS);
        }
    }
}
