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
    private final boolean atWorldCreation;
    private VillageStyle style;
    private final Map<VillageLayout.Lot,BlockPos> origins=new LinkedHashMap<>();

    VillageStart(ServerLevel level,BlockPos center,boolean atWorldCreation) {
        this.level=level;
        this.style=VillageStyle.at(level.getSeed(),center);
        this.center=center;
        this.atWorldCreation=atWorldCreation;
    }

    private static boolean soil(BlockState state) {
        return state.is(GRASS_BLOCK) || state.is(DIRT) || state.is(COARSE_DIRT) || state.is(PODZOL)
                || state.is(SAND) || state.is(RED_SAND) || state.is(GRAVEL) || state.is(STONE)
                || state.is(MYCELIUM) || state.is(ROOTED_DIRT) || state.is(MOSS_BLOCK) || state.is(SNOW_BLOCK)
                || state.is(DIORITE) || state.is(GRANITE) || state.is(ANDESITE) || state.is(TUFF)
                || state.is(CLAY) || state.is(CALCITE) || state.is(RED_SANDSTONE) || state.is(SANDSTONE);
    }
    private static boolean vegetation(BlockState state) {
        return state.isAir() || state.is(SHORT_GRASS) || state.is(TALL_GRASS) || state.is(FERN)
                || state.is(LARGE_FERN) || state.is(SNOW) || state.is(BlockTags.SMALL_FLOWERS)
                || state.is(VINE) || state.is(BROWN_MUSHROOM) || state.is(RED_MUSHROOM)
                || state.is(PINK_PETALS) || state.is(MOSS_CARPET) || state.is(SWEET_BERRY_BUSH)
                || state.is(DEAD_BUSH) || state.is(SUNFLOWER) || state.is(LILAC) || state.is(PEONY) || state.is(ROSE_BUSH)
                || state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
    }

    private static boolean wildWood(BlockState state) {
        return state.is(OAK_LOG) || state.is(BIRCH_LOG) || state.is(SPRUCE_LOG) || state.is(DARK_OAK_LOG)
                || state.is(ACACIA_LOG) || state.is(CHERRY_LOG) || state.is(JUNGLE_LOG)
                || state.is(MUSHROOM_STEM) || state.is(BROWN_MUSHROOM_BLOCK) || state.is(RED_MUSHROOM_BLOCK);
    }

    // A heightmap may return a branch or mushroom cap with air below it.
    // On virgin ground descend to the actual soil, never through water or structures.
    static int ground(int top,boolean virgin,java.util.function.IntFunction<BlockState> block) {
        if (top< -6 || top>(virgin?26:14)) return Integer.MIN_VALUE;
        boolean canopy=virgin && block.apply(top).getBlock() instanceof LeavesBlock
                && !block.apply(top).getValue(LeavesBlock.PERSISTENT);
        int wood=0;
        for (int dy=top-1;dy>=(virgin?-24:-7);dy--) {
            var state=block.apply(dy);
            if (state.hasBlockEntity() || !state.getFluidState().isEmpty()) return Integer.MIN_VALUE;
            if (soil(state)) return wood==1 && !canopy ? Integer.MIN_VALUE : dy+1;
            if (state.is(SNOW)) continue;
            if (virgin && wildWood(state)) {
                wood++;
                if (state.is(BROWN_MUSHROOM_BLOCK) || state.is(RED_MUSHROOM_BLOCK)) canopy=true;
                continue;
            }
            if (!vegetation(state)) return Integer.MIN_VALUE;
            if (state.getBlock() instanceof LeavesBlock || state.isAir() && wood>0) canopy=true;
        }
        return Integer.MIN_VALUE;
    }

    private boolean prepareColumn(BlockPos base,int height,boolean road) {
        if (!level.isLoaded(base) || level.isOutsideBuildHeight(base.above(height))
                || level.isOutsideBuildHeight(base.below(7))) return false;
        int top=level.getHeight(atWorldCreation?Heightmap.Types.WORLD_SURFACE:Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,base.getX(),base.getZ())-base.getY();
        int offset=ground(top,atWorldCreation,dy->level.getBlockState(base.above(dy)));
        if (offset>6 || offset< -6) return false;
        int clearTo=Math.max(height,top);
        if (level.isOutsideBuildHeight(base.above(clearTo))) return false;
        for (int dy=Math.min(offset,-1);dy<=clearTo;dy++) {
            BlockPos p=base.above(dy);
            var state=level.getBlockState(p);
            if (state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
            if (dy<offset ? !soil(state) : !vegetation(state) && !(atWorldCreation && dy<top && wildWood(state))) return false;
            if (dy< -1) changes.put(p,DIRT.defaultBlockState());
            else if (dy==-1) {
                int z=Math.abs(base.getZ()-center.getZ());
                Block surface=!road?GRASS_BLOCK:z==0?COARSE_DIRT:z==2?COBBLESTONE:DIRT_PATH;
                changes.putIfAbsent(p,surface.defaultBlockState());
            }
            else if (!state.isAir()) changes.put(p,AIR.defaultBlockState());
        }
        return true;
    }

    boolean prepare() {
        return prepareLots(VillageLayout.LOTS,true);
    }
    // Each side street sits on its own level. Failed side streets never disturb the core.
    int prepareHomes(boolean load) {
        int added=0;
        var random=new Random(VillageStyle.mix(level.getSeed(),center)^48231L);
        int target=2+random.nextInt(3);
        for (int sign:new int[]{1,-1}) {
            if (added>=target) break;
            var middle=center.offset(sign*21,0,0);
            boolean ready=true;
            for (int dx:new int[]{-7,7}) for (int dz:new int[]{-12,12}) {
                var point=middle.offset(dx,0,dz);
                if (load) level.getChunkAt(point);
                else if (level.getChunkSource().getChunkNow(point.getX()>>4,point.getZ()>>4)==null) ready=false;
            }
            if (!ready) continue;
            var top=level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,middle);
            int adjustment=ground(0,atWorldCreation,i->level.getBlockState(top.above(i)));
            if (adjustment==Integer.MIN_VALUE) continue;
            if (!load && atWorldCreation && !VillageQueue.of(level).untouched(level,middle)) continue;
            int rise=top.getY()+adjustment-center.getY();
            if (Math.abs(rise)>6) continue;
            var wing=new VillageStart(level,middle.above(rise),atWorldCreation);
            wing.style=style;
            var lots=new ArrayList<VillageLayout.Lot>();
            lots.add(new VillageLayout.Lot(ColonyBlockKind.RESIDENCE,1,-2,2));
            if (target-added>1) lots.add(new VillageLayout.Lot(ColonyBlockKind.RESIDENCE,-1,2,0));
            boolean valid=true;
            for (int i=1;i<=11 && valid;i++) for (int dz=-1;dz<=1;dz++) {
                int step=Math.round(rise*i/11f);
                var foot=center.offset(sign*(10+i),step,dz);
                if (level.getChunkSource().getChunkNow(foot.getX()>>4,foot.getZ()>>4)==null
                        || !wing.prepareColumn(foot,4,true)) {valid=false;break;}
            }
            if (!valid || !wing.prepareLots(lots,false)) continue;
            // Include the side street in the same commit and rollback as the town hall.
            if (wing.changes.keySet().stream().anyMatch(changes::containsKey)) continue;
            changes.putAll(wing.changes);
            for (var lot:lots) {
                var key=new VillageLayout.Lot(lot.kind(),sign*21+lot.x(),lot.z(),lot.turns());
                controls.put(key,wing.controls.get(lot));
                origins.put(key,wing.origins.get(lot));
            }
            added+=lots.size();
        }
        return added;
    }
    private boolean prepareLots(List<VillageLayout.Lot> lots,boolean main) {
        if (main) for (int x=-10;x<=10;x++) for (int z=-2;z<=2;z++) if (VillageLayout.road(x,z)
                && !prepareColumn(center.offset(x,0,z),4,true)) return false;
        for (var lot:lots) {
            var plan=lot.plan();
            BlockPos origin=center.offset(lot.x(),0,lot.z());
            var facing=ColonySites.direction(0,lot.turns());
            var box=ColonySites.box(origin,lot.turns(),plan,0);
            for (int x=box.minX();x<=box.maxX();x++) for (int z=box.minZ();z<=box.maxZ();z++) {
                if (!prepareColumn(new BlockPos(x,center.getY(),z),plan.maxY()+1,false)) return false;
            }
            if (!placeDesign(changes,lot,origin,style)) return false;
            origins.put(lot,origin);
            BlockPos marker=ColonySites.controlAt(origin,facing,lot.kind());
            var block=ColonyBlocks.block(lot.kind());
            if (block==null || changes.containsKey(marker) && !changes.get(marker).isAir()) return false;
            changes.put(marker,block.defaultBlockState().setValue(ColonyBlock.teen_pro_YT_FACING,facing));
            controls.put(lot,marker);
        }
        for (var p:changes.keySet()) if (!level.isLoaded(p) || level.getBlockEntity(p)!=null) return false;
        if (main) for (int dx:VillageLayout.ARRIVALS) {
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
        return placeDesign(changes,lot,origin,VillageStyle.OAK);
    }
    private static boolean placeDesign(Map<BlockPos,BlockState> changes,VillageLayout.Lot lot,BlockPos origin,VillageStyle style) {
        for (var cell:lot.plan().cells()) {
            var material=cell.material();
            if (material==BuildMaterial.CLEAR) continue;
            BlockPos pos=ColonySites.world(origin,lot.turns(),cell.x(),cell.y(),cell.z());
            Direction direction=ColonySites.direction(cell.facing(),lot.turns());
            var state=ColonyMaterials.state(new ItemStack(style.item(material)),direction);
            if (state==null) return false;
            if (material==BuildMaterial.BED) {
                state=state.setValue(BedBlock.PART,BedPart.FOOT);
                changes.put(pos.relative(direction),state.setValue(BedBlock.PART,BedPart.HEAD));
            }
            changes.put(pos,state);
        }
        if (lot.kind()==ColonyBlockKind.WAREHOUSE) WarehouseChests.pair(changes);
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
            hut.anchor(origins.get(lot));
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
            if (service!=null) service.registry().beforeMutation();
            if (!apply(colony)) return false;
            if (service!=null) service.registry().addColony(colony);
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
