package colonyloom.minecraft.life;

import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.RichText;
import colonyloom.core.life.structure.BuildCell;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.core.life.structure.BuildPlan;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.core.life.state.Journal;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.life.state.Records.Activity;
import colonyloom.gameplay.life.Job;
import colonyloom.minecraft.life.block.ColonyBlock;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.block.ColonyBlocks;
import colonyloom.minecraft.life.block.ConstructionTapeBlock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.ColonyStock.Store;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

public final class ColonySites {
    public record Settings(int ticksPerBlock, boolean freeMaterials, boolean mayor, int mayorInterval) {
        public Settings {
            ticksPerBlock = Math.max(1, Math.min(200, ticksPerBlock));
            mayorInterval = Math.max(20, Math.min(12_000, mayorInterval));
        }

        public static Settings defaults() { return new Settings(10, false, true, 200); }
    }

    public record Status(int stage, int done, int total, int skipped, BuildMaterial missing, Map<BuildMaterial, Integer> needed, Map<BuildMaterial, Integer> stock, Map<BuildMaterial,Integer> placed, Map<BuildMaterial,Integer> caravan) {}

    public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public boolean contains(BlockPos pos) {
            return pos.getX() >= minX && pos.getX() <= maxX && pos.getY() >= minY && pos.getY() <= maxY && pos.getZ() >= minZ && pos.getZ() <= maxZ;
        }

        public boolean touches(Box other, int margin) {
            return minX - margin <= other.maxX && maxX + margin >= other.minX && minZ - margin <= other.maxZ && maxZ + margin >= other.minZ;
        }
    }

    record Site(ServerLevel level, BlockPos pos, UUID colony, long ordered, Job job) {}

    private record Supply(Container container, int slot, ItemStack stack) {
        boolean available() {
            return container==null || !container.getItem(slot).isEmpty()
                    && ItemStack.isSameItemSameComponents(container.getItem(slot),stack);
        }
        void take() {
            if (container == null) return;
            container.removeItem(slot, 1);
            container.setChanged();
        }
    }

    private record Stores(long tick, List<BlockPos> positions) {}

    static final Direction[] teen_pro_YT_HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    static final int teen_pro_YT_SKIPS = 256;
    static final int teen_pro_YT_CREW = 6;
    static final int teen_pro_YT_REFRESH = 20;
    static final int teen_pro_YT_STORE_REFRESH = 100;
    static final int teen_pro_YT_STORE_MARGIN = 2;
    static final int teen_pro_YT_STORES = 64;
    static final int teen_pro_YT_TAPE_REACH = 2;
    static final int teen_pro_YT_PATIENCE = 40;
    static final int teen_pro_YT_COMPLAIN_EVERY = 600;
    static final int teen_pro_YT_NOTICE_RANGE = 48;
    static final float teen_pro_YT_CLEAR_HARDNESS = 3.0F;

    private final MinecraftLifeService teen_pro_YT_service;
    private final MinecraftServer teen_pro_YT_server;
    private final Map<UUID, Site> teen_pro_YT_current = new HashMap<>();
    private final Map<UUID, Stores> teen_pro_YT_stores = new HashMap<>();
    private final Map<UUID, BlockPos> teen_pro_YT_spots = new HashMap<>();
    private final Map<UUID, Long> teen_pro_YT_complaints = new HashMap<>();
    private volatile Settings teen_pro_YT_settings = Settings.defaults();
    private boolean teen_pro_YT_dirty = true;
    private long teen_pro_YT_tick;

    ColonySites(MinecraftLifeService service, MinecraftServer server) {
        teen_pro_YT_service = service;
        teen_pro_YT_server = server;
    }

    public Settings settings() { return teen_pro_YT_settings; }

    public void settings(Settings settings) { if (settings != null) teen_pro_YT_settings = settings; }

    public static int turns(Direction facing) {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    public static Direction direction(int facing, int turns) { return teen_pro_YT_HORIZONTAL[Math.floorMod(facing + turns, 4)]; }

    public static BlockPos world(BlockPos hut, int turns, int x, int y, int z) {
        return new BlockPos(hut.getX() + BuildPlan.rotateX(x, z, turns), hut.getY() + y, hut.getZ() + BuildPlan.rotateZ(x, z, turns));
    }

    public static Box box(BlockPos hut, int turns, BuildPlan plan, int margin) {
        BlockPos a = world(hut, turns, plan.minX() - margin, -1 - margin, plan.minZ() - margin);
        BlockPos b = world(hut, turns, plan.maxX() + margin, Renovation.maxY(plan) + margin, plan.maxZ() + margin);
        return new Box(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), b.getY(), Math.max(a.getZ(), b.getZ()));
    }

    public static ColonyBlockKind kind(BlockState state) { return state.getBlock() instanceof ColonyBlock block ? block.kind() : null; }

    void tick(long tick) {
        teen_pro_YT_tick = tick;
        if (teen_pro_YT_dirty || tick % teen_pro_YT_REFRESH == 0) refresh();
        if (teen_pro_YT_current.isEmpty() || tick % teen_pro_YT_settings.ticksPerBlock() != 0) return;
        Map<UUID, List<LifeState>> crews = new HashMap<>();
        for (LifeState state : teen_pro_YT_service.life().states()) {
            Activity activity = state.activity();
            if (state.deceased() || activity == null || !activity.performing() || !LifeIds.teen_pro_YT_WORK_SITE.equals(activity.activityId())) continue;
            if (teen_pro_YT_current.containsKey(state.colonyId())) crews.computeIfAbsent(state.colonyId(), ignored -> new ArrayList<>()).add(state);
        }
        for (Map.Entry<UUID, List<LifeState>> crew : crews.entrySet()) {
            Site site = teen_pro_YT_current.get(crew.getKey());
            if (site == null || !site.level().isLoaded(site.pos()) || !(site.level().getBlockEntity(site.pos()) instanceof ColonyBlockEntity entity)
                    || entity.stage() != ColonyBlockEntity.teen_pro_YT_BUILDING) {
                teen_pro_YT_dirty = true;
                continue;
            }
            if (entity.paused()) { teen_pro_YT_dirty=true; continue; }
            int initial=entity.progress();
            int worked = 0;
            for (LifeState builder : crew.getValue()) {
                if (worked++ >= teen_pro_YT_CREW) break;
                int actions = 1 + builder.level(Skill.CONSTRUCTION) / 8;
                boolean finished = false;
                for (int i = 0; i < actions && !finished; i++) finished = act(site, entity, builder);
                if (finished) {
                    if (kind(entity.getBlockState())==ColonyBlockKind.WAREHOUSE)
                        WarehouseChests.join(site.level(),entity.origin(),turns(entity.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING)));
                    complete(site, entity);
                    break;
                }
            }
            if (entity.progress()!=initial) blockedUntil.remove(entity);
            else if (entity.missing()!=null && !"delivery".equals(entity.missing())
                    && blockedUntil.getOrDefault(entity,0L)<=tick) {
                blockedUntil.put(entity,tick+200);
                teen_pro_YT_dirty=true;
            }
        }
    }

    private final java.util.Set<ColonyBlockEntity> checkedWarehouses =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private final Map<ColonyBlockEntity,Long> blockedUntil=new java.util.WeakHashMap<>();
    void reschedule(ColonyBlockEntity hut) {
        blockedUntil.remove(hut);
        teen_pro_YT_dirty=true;
    }
    static int compareOrders(int pa,long ta,long a,int pb,long tb,long b) {
        int compared=Integer.compare(pb,pa);
        if (compared==0) compared=Long.compare(ta,tb);
        return compared!=0?compared:Long.compare(a,b);
    }

    private final Map<UUID,List<OrderOffice.Need>> shortages=new HashMap<>();
    List<OrderOffice.Need> shortages(UUID colony) {
        return teen_pro_YT_settings.freeMaterials()?List.of():shortages.getOrDefault(colony,List.of());
    }

    private void refresh() {
        shortages.clear();
        teen_pro_YT_dirty = false;
        var previous=new HashMap<>(teen_pro_YT_current);
        teen_pro_YT_current.clear();
        Map<UUID,ColonyBlockEntity> selected=new HashMap<>();
        for (ServerLevel level : teen_pro_YT_server.getAllLevels()) {
            for (ColonyBlockEntity entity : ColonyBlocks.loaded(level)) {
                if (entity.stage()==ColonyBlockEntity.teen_pro_YT_DONE && entity.colony()!=null
                        && kind(entity.getBlockState())==ColonyBlockKind.WAREHOUSE && checkedWarehouses.add(entity))
                    WarehouseChests.join(level,entity.origin(),turns(entity.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING)));
                if (entity.stage() != ColonyBlockEntity.teen_pro_YT_BUILDING || entity.colony() == null) continue;
                if (entity.paused()) continue;
                OrderOffice.Need request=OrderOffice.shortage(entity.missing(),entity.tier());
                if (request!=null) {
                    var list=shortages.computeIfAbsent(entity.colony(),id->new ArrayList<>());
                    if (!list.contains(request)) list.add(request);
                }
                var known=selected.get(entity.colony());
                BlockPos pos=entity.getBlockPos();
                if (known!=null) {
                    int a=known.priority()-(blockedUntil.getOrDefault(known,0L)>teen_pro_YT_tick?20:0);
                    int b=entity.priority()-(blockedUntil.getOrDefault(entity,0L)>teen_pro_YT_tick?20:0);
                    if (compareOrders(a,known.ordered(),known.getBlockPos().asLong(),b,entity.ordered(),pos.asLong())<=0) continue;
                }
                BlockState state = entity.getBlockState();
                if (kind(state) == null) continue;
                BlockPos stand = stand(level, entity.origin(), state.getValue(ColonyBlock.teen_pro_YT_FACING));
                selected.put(entity.colony(),entity);
                teen_pro_YT_current.put(entity.colony(), new Site(level, pos.immutable(), entity.colony(), entity.ordered(),
                        new Job(LifeIds.teen_pro_YT_WORK_SITE, new WorldPosition(level.dimension().location().toString(), stand.getX(), stand.getY(), stand.getZ()))));
            }
        }
        teen_pro_YT_spots.keySet().retainAll(teen_pro_YT_current.keySet());
        for (var entry:teen_pro_YT_current.entrySet()) {
            var was=previous.get(entry.getKey());
            if (was!=null && !was.pos().equals(entry.getValue().pos())) teen_pro_YT_spots.remove(entry.getKey());
        }
    }

    static BlockPos stand(ServerLevel level, BlockPos hut, Direction facing) {
        BlockPos front = hut.relative(facing);
        BlockPos[] options = {front, front.relative(facing.getClockWise()), front.relative(facing.getCounterClockWise()), front.relative(facing)};
        for (BlockPos option : options) for (int dy = 0; dy >= -2; dy--) {
            BlockPos feet = option.above(dy);
            if (ColonyFounding.standable(level, feet)) return feet;
        }
        return front;
    }

    Job job(UUID colonyId) {
        Site site = colonyId == null ? null : teen_pro_YT_current.get(colonyId);
        return site == null ? null : site.job();
    }

    BlockPos spot(UUID colonyId) { return colonyId == null ? null : teen_pro_YT_spots.get(colonyId); }

    record Trip(BlockPos site,BlockPos target,long expires) {
        boolean same(BlockPos order,BlockPos goal) {return site.equals(order) && target.equals(goal);}
    }
    private final Map<CitizenEntity,Map<BlockPos,Long>> unreachable=new java.util.WeakHashMap<>();
    private boolean avoided(CitizenEntity worker,Container from) {
        return from instanceof BlockEntity block && unreachable.getOrDefault(worker,Map.of())
                .getOrDefault(block.getBlockPos(),0L)>teen_pro_YT_tick;
    }
    static Trip journey(Trip old,BlockPos site,BlockPos target,long tick) {
        return old!=null && old.same(site,target)?old:new Trip(site,target,tick+600);
    }
    private final Map<CitizenEntity,Trip> trips = new java.util.WeakHashMap<>();
    private boolean go(CitizenEntity worker,Site site,BlockPos target) {
        if (target.distToCenterSqr(worker.getX(),worker.getY(),worker.getZ())<=10
                && ResidentRoute.clear(worker,target,worker.getEyePosition())) {
            trips.remove(worker);
            return false;
        }
        Trip old=trips.get(worker);
        Trip trip=journey(old,site.pos(),target,teen_pro_YT_tick);
        if (trip.expires()<=teen_pro_YT_tick) {
            trips.remove(worker);
            var skip=unreachable.computeIfAbsent(worker,x->new HashMap<>());
            skip.values().removeIf(t->t<=teen_pro_YT_tick);
            skip.put(target.immutable(),teen_pro_YT_tick+1200);
            if (site.level().getBlockEntity(site.pos()) instanceof ColonyBlockEntity hut) {
                hut.missing("blocked");
                blockedUntil.put(hut,teen_pro_YT_tick+200);
                teen_pro_YT_dirty=true;
            }
            return true;
        }
        trips.put(worker,trip);
        if (old!=trip) {
            var state=teen_pro_YT_service.life().byBody(worker.citizenId());
            if (state!=null) teen_pro_YT_service.hurry(state.citizenId());
        }
        return true;
    }

    BlockPos approach(UUID colonyId,Mob body) {
        if (body instanceof CitizenEntity worker) {
            var trip=trips.get(worker);
            if (trip!=null && trip.expires()>=teen_pro_YT_tick && trip.site().equals(current(colonyId))) return trip.target();
        }
        return approach(colonyId);
    }

    BlockPos approach(UUID colonyId) {
        Site site = colonyId == null ? null : teen_pro_YT_current.get(colonyId);
        BlockPos spot = site == null ? null : teen_pro_YT_spots.get(colonyId);
        if (spot == null || !site.level().isLoaded(site.pos())) return null;
        BlockState state = site.level().getBlockState(site.pos());
        ColonyBlockKind kind = kind(state);
        if (kind == null) return null;
        int turns = turns(state.getValue(ColonyBlock.teen_pro_YT_FACING));
        BlockPos best = null;
        long bestDistance = Long.MAX_VALUE;
        if (!(site.level().getBlockEntity(site.pos()) instanceof ColonyBlockEntity anchor)) return null;
        for (int[] cell : kind.plan().ring()) {
            BlockPos base = world(anchor.origin(), turns, cell[0], 0, cell[1]);
            long dx = base.getX() - spot.getX(), dz = base.getZ() - spot.getZ(), distance = dx * dx + dz * dz;
            if (distance >= bestDistance) continue;
            for (int dy = 1; dy >= -2; dy--) {
                BlockPos feet = base.above(dy);
                if (!ColonyFounding.standable(site.level(), feet)) continue;
                best = feet;
                bestDistance = distance;
                break;
            }
        }
        return best;
    }

    public BlockPos current(UUID colonyId) {
        Site site = colonyId == null ? null : teen_pro_YT_current.get(colonyId);
        return site == null ? null : site.pos();
    }

    public boolean order(ServerLevel level, ColonyBlockEntity entity) {
        BlockState state = entity.getBlockState();
        ColonyBlockKind kind = kind(state);
        if (kind == null || entity.colony() == null || entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING) return false;
        entity.upgradeIron(0);
        entity.order(level.getGameTime());
        reschedule(entity);
        if (!entity.repairing()) tape(level, entity.origin(), turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)), kind.plan());
        teen_pro_YT_dirty = true;
        return true;
    }

    public ColonyBlockKind conflict(ServerLevel level, ColonyBlockEntity entity) {
        BlockState state = entity.getBlockState();
        ColonyBlockKind kind = kind(state);
        if (kind == null) return null;
        Box own = box(entity.origin(), turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)), kind.plan(), 0);
        for (ColonyBlockEntity other : ColonyBlocks.loaded(level)) {
            if (other == entity) continue;
            BlockState otherState = other.getBlockState();
            ColonyBlockKind otherKind = kind(otherState);
            if (otherKind == null) continue;
            if (own.contains(other.getBlockPos())) return otherKind;
            if (other.stage() == ColonyBlockEntity.teen_pro_YT_IDLE) continue;
            if (own.touches(box(other.origin(), turns(otherState.getValue(ColonyBlock.teen_pro_YT_FACING)), otherKind.plan(), 0), 0)) return otherKind;
        }
        return null;
    }

    public boolean cancel(ServerLevel level, ColonyBlockEntity entity) {
        if (entity.stage() != ColonyBlockEntity.teen_pro_YT_BUILDING) return false;
        entity.stage(entity.upgrading() || entity.repairing()?ColonyBlockEntity.teen_pro_YT_DONE:ColonyBlockEntity.teen_pro_YT_IDLE);
        entity.upgradeIron(0);
        untape(level, entity);
        teen_pro_YT_dirty = true;
        return true;
    }

    public void removed(ServerLevel level, ColonyBlockEntity entity) {
        if (kind(entity.getBlockState())==ColonyBlockKind.TOWN_HALL && level==level.getServer().overworld())
            Ruins.of(level).remove(entity.getBlockPos());
        untape(level, entity);
        teen_pro_YT_dirty = true;
    }

    private static void untape(ServerLevel level, ColonyBlockEntity entity) {
        BlockState state = entity.getBlockState();
        ColonyBlockKind kind = kind(state);
        if (kind != null) untape(level, entity.origin(), turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)), kind.plan());
    }

    static void tape(ServerLevel level, BlockPos hut, int turns, BuildPlan plan) {
        Block tape = ColonyBlocks.tape();
        if (tape == null) return;
        List<int[]> ring = plan.ring();
        BlockPos[] spots = new BlockPos[ring.size()];
        for (int i = 0; i < spots.length; i++) spots[i] = tapeSpot(level, world(hut, turns, ring.get(i)[0], 0, ring.get(i)[1]), tape);
        for (int i = 0; i < spots.length; i++) {
            if (spots[i] == null) continue;
            BlockState state = tape.defaultBlockState();
            for (int step = -1; step <= 1; step += 2) {
                BlockPos other = spots[Math.floorMod(i + step, spots.length)];
                if (other == null) continue;
                int dx = Integer.signum(other.getX() - spots[i].getX()), dz = Integer.signum(other.getZ() - spots[i].getZ());
                state = ConstructionTapeBlock.connect(state, dx > 0 ? Direction.EAST : dx < 0 ? Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH);
            }
            level.setBlock(spots[i], state, Block.UPDATE_CLIENTS);
        }
    }

    private static BlockPos tapeSpot(ServerLevel level, BlockPos base, Block tape) {
        if (!level.isLoaded(base)) return null;
        for (int dy : new int[]{0, 1, -1, 2, -2}) {
            BlockPos pos = base.above(dy);
            BlockState state = level.getBlockState(pos);
            if (!state.is(tape) && !(state.canBeReplaced() && state.getFluidState().isEmpty())) continue;
            BlockState below = level.getBlockState(pos.below());
            if (!below.canBeReplaced() && !below.is(tape)) return pos;
        }
        return null;
    }

    static void untape(ServerLevel level, BlockPos hut, int turns, BuildPlan plan) {
        Block tape = ColonyBlocks.tape();
        if (tape == null) return;
        for (int[] cell : plan.ring()) {
            BlockPos base = world(hut, turns, cell[0], 0, cell[1]);
            if (!level.isLoaded(base)) continue;
            for (int dy = -teen_pro_YT_TAPE_REACH; dy <= teen_pro_YT_TAPE_REACH; dy++) {
                BlockPos pos = base.above(dy);
                if (level.getBlockState(pos).is(tape)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static boolean clearable(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || state.hasBlockEntity() || state.getBlock() instanceof ColonyBlock || !state.getFluidState().isEmpty()) return false;
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0 && hardness <= teen_pro_YT_CLEAR_HARDNESS;
    }

    private static boolean crowded(ServerLevel level, BlockPos pos, BlockState placed) {
        return !placed.getCollisionShape(level, pos).isEmpty() && !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty();
    }

    private final Map<CitizenEntity,Long> nextGear=new java.util.WeakHashMap<>();
    private int builderTier(Site site) {
        int tier=1;
        for (var hut:ColonyBlocks.loaded(site.level()))
            if (site.colony().equals(hut.colony()) && kind(hut.getBlockState())==ColonyBlockKind.BUILDER_HUT
                    && (hut.stage()==ColonyBlockEntity.teen_pro_YT_DONE || hut.upgrading())) tier=Math.max(tier,hut.tier());
        return tier;
    }

    private List<Store> sources(Site site) {
        return containers(site.level(),site.colony()).stream().map(Store::of).toList();
    }

    private ItemStack selectTool(Site site,CitizenEntity worker,BlockState state,int tier) {
        return WorkerGear.tool(worker,sources(site),
                s->s.getDestroySpeed(state)>1F && (!state.requiresCorrectToolForDrops() || s.isCorrectToolForDrops(state)),tier);
    }

    private void waitForTool(LifeState builder,BlockState state) {
        long last=teen_pro_YT_complaints.getOrDefault(builder.colonyId(),-1000L);
        if (teen_pro_YT_tick-last<teen_pro_YT_COMPLAIN_EVERY) return;
        teen_pro_YT_complaints.put(builder.colonyId(),teen_pro_YT_tick);
        teen_pro_YT_service.speak(builder.citizenId(), RichText.literal(state.is(BlockTags.MINEABLE_WITH_PICKAXE)
                ? "Нужна подходящая кирка" : "Нужен инструмент для расчистки"));
    }

    private boolean clear(Site site,CitizenEntity worker,BlockPos pos,int tier,LifeState builder) {
        var level=site.level();
        if (level.getBlockEntity(site.pos()) instanceof ColonyBlockEntity e && returnToSite(worker,site,e)) return false;
        var state=level.getBlockState(pos);
        ItemStack tool=selectTool(site,worker,state,tier);
        if (tool.isEmpty() && state.requiresCorrectToolForDrops() && !teen_pro_YT_settings.freeMaterials()) {
            if (level.getBlockEntity(site.pos()) instanceof ColonyBlockEntity building) building.missing("tool");
            waitForTool(builder,state);
            return false;
        }
        var loot=Block.getDrops(state,level,pos,null,worker,tool);
        if (!level.destroyBlock(pos,false,worker)) return false;
        for (var stack:loot) {
            var rest=ColonyStock.put(List.of(Store.of(worker.inventory())),stack);
            if (!rest.isEmpty()) Block.popResource(level,pos,rest);
        }
        WorkRole.wear(tool);
        if (level.getBlockEntity(site.pos()) instanceof ColonyBlockEntity building) building.missing(null);
        worker.inventory().setChanged();
        return true;
    }

    private boolean renovate(Site site,ColonyBlockEntity entity,LifeState builder,CitizenEntity worker,
                             ColonyBlockKind kind,int turns,int tier) {
        var level=site.level();
        boolean repair=entity.repairing();
        var cells=repair?Renovation.details(kind.plan()):Renovation.work(kind.plan(),entity.tier());
        int offset=repair?kind.plan().size():0;
        int index=entity.progress()-offset;
        if (repair && (index>=cells.size() || cells.get(index).tier()>=entity.tier())) return true;
        if (index>=cells.size()) {
            // A player can remove a finished part while the builder fetches the last ingots.
            for (int i=0;i<cells.size();i++) {
                var part=cells.get(i);
                var c=part.cell();
                var at=world(entity.origin(),turns,c.x(),c.y(),c.z());
                if (!level.isLoaded(at)) return false;
                if (!part.installed(level.getBlockState(at))) { entity.progress(i); return false; }
            }
            if (returnToSite(worker,site,entity)) return false;
            if (teen_pro_YT_settings.freeMaterials()) return true;
            var iron=new ArrayList<>(sources(site));
            iron.addFirst(Store.of(worker.inventory()));
            if (ColonyStock.take(iron,List.of(ColonyStock.Need.of(Items.IRON_INGOT,entity.upgradeIron())))) return true;
            entity.missing("iron_ingot");
            return false;
        }
        var part=cells.get(index);
        var cell=part.cell();
        var material=Renovation.block(part.tier());
        var pos=world(entity.origin(),turns,cell.x(),cell.y(),cell.z());
        if (level.isOutsideBuildHeight(pos)) { entity.missing("blocked"); return false; }
        if (!level.isLoaded(pos)) return false;
        var old=level.getBlockState(pos);
        if (part.installed(old) || repair && !repairSpace(old)) {
            entity.progress(offset+index+1);
            return false;
        }
        boolean expected=!part.addition() && (ColonyMaterials.matches(cell.material(),old)
                || cell.y()==-1 && (old.is(BlockTags.DIRT) || old.is(BlockTags.SAND)));
        if (old.hasBlockEntity() || !old.getFluidState().isEmpty() || !old.canBeReplaced()
                && (!expected || !clearable(level,pos,old))) {
            entity.missing("blocked");
            return false;
        }
        ItemStack tool=old.canBeReplaced()?ItemStack.EMPTY:selectTool(site,worker,old,tier);
        if (old.requiresCorrectToolForDrops() && tool.isEmpty() && !teen_pro_YT_settings.freeMaterials()) {
            entity.missing("pickaxe");
            waitForTool(builder,old);
            return false;
        }
        var bag=worker.inventory();
        if (!teen_pro_YT_settings.freeMaterials() && bag.countItem(material)==0) {
            Supply available=null;
            for (Container chest:containers(level,site.colony())) {
                if (avoided(worker,chest)) continue;
                for (int i=0;i<chest.getContainerSize();i++) if (chest.getItem(i).is(material)) {
                    available=new Supply(chest,i,chest.getItem(i).copyWithCount(1));
                    break;
                }
                if (available!=null) break;
            }
            if (available==null || fetch(site,worker,available,Math.min(16,cells.size()-index))==null) {
                if (available==null) trips.remove(worker);
                entity.missing(trips.containsKey(worker)?"delivery":repair?"detail"+part.tier():"masonry");
                return false;
            }
        }
        if (returnToSite(worker,site,entity)) return false;
        var next=ColonyMaterials.state(new ItemStack(material),Direction.NORTH);
        if (next==null || crowded(level,pos,next)) return false;
        var loot=old.canBeReplaced() || teen_pro_YT_settings.freeMaterials() ? List.<ItemStack>of()
                : Block.getDrops(old,level,pos,null,worker,tool);
        if (!level.setBlock(pos,next,Block.UPDATE_ALL)) return false;
        if (!teen_pro_YT_settings.freeMaterials()) ColonyStock.takeOne(List.of(Store.of(bag)),s->s.is(material));
        WorkRole.wear(tool);
        bag.setChanged();
        for (var drop:loot) {
            var rest=ColonyStock.put(List.of(Store.of(bag)),drop);
            if (!rest.isEmpty()) Block.popResource(level,pos,rest);
        }
        entity.missing(null);
        builder.xp(Skill.CONSTRUCTION,builder.xp(Skill.CONSTRUCTION)+1);
        worked(site,entity,builder,pos,offset+index+1,offset+cells.size()+1);
        return false;
    }

    private boolean act(Site site, ColonyBlockEntity entity, LifeState builder) {
        ServerLevel level = site.level();
        BlockPos hut = entity.origin();
        BlockState hutState = entity.getBlockState();
        ColonyBlockKind kind = kind(hutState);
        if (kind == null) return false;
        int turns = turns(hutState.getValue(ColonyBlock.teen_pro_YT_FACING));
        if (!(teen_pro_YT_service.entity(builder.citizenId()) instanceof CitizenEntity worker)
                || worker.level()!=level || !worker.isAlive() || worker.survival().active() || worker.isQuarantined()
                || teen_pro_YT_service.campaign().deployed(worker.getUUID())) return false;
        int tier=builderTier(site);
        if (teen_pro_YT_tick>=nextGear.getOrDefault(worker,0L)) {
            nextGear.put(worker,teen_pro_YT_tick+200);
            WorkerGear.armor(worker,sources(site),tier);
        }
        if (entity.upgrading()) return renovate(site,entity,builder,worker,kind,turns,tier);
        List<BuildCell> cells = kind.plan().cells();
        int index = entity.progress();
        if (entity.repairing() && entity.tier()>1 && index>=cells.size())
            return renovate(site,entity,builder,worker,kind,turns,tier);
        for (int skips = 0; index < cells.size() && skips < teen_pro_YT_SKIPS; skips++) {
            BuildCell cell = cells.get(index);
            BlockPos pos = world(hut, turns, cell.x(), cell.y(), cell.z());
            if (!level.isLoaded(pos)) break;
            if (pos.equals(entity.getBlockPos()) || level.isOutsideBuildHeight(pos)) { index++; continue; }
            BlockState state = level.getBlockState(pos);
            BuildMaterial material = cell.material();
            if (material == BuildMaterial.CLEAR) {
                index++;
                if (entity.repairing()) continue;
                BuildMaterial planned = kind.plan().at(cell.x(), cell.y(), cell.z());
                if (planned != null && (ColonyMaterials.matches(planned, state) || cell.y()==-1 && state.getBlock().asItem()==Renovation.block(Renovation.section(cell.x(),cell.z()))) || state.is(BlockTags.CROPS) || !clearable(level, pos, state)) continue;
                if (!clear(site,worker,pos,tier,builder)) return false;
                return worked(site, entity, builder, pos, index, cells.size());
            }
            if (entity.repairing() && Renovation.upgraded(kind.plan(),cell,entity.tier())) {index++;continue;}
            if (ColonyMaterials.matches(material, state) || Renovation.installed(cell,state)) { index++; continue; }
            if (entity.repairing() && !repairSpace(state)) {entity.skip();index++;continue;}
            if (!state.canBeReplaced()) {
                if (clearable(level, pos, state)) {
                    if (!clear(site,worker,pos,tier,builder)) return false;
                    return worked(site, entity, builder, pos, index, cells.size());
                }
                entity.skip();
                index++;
                continue;
            }
            Direction direction = direction(cell.facing(), turns);
            BlockPos head = material == BuildMaterial.BED ? pos.relative(direction) : null;
            if (head != null) {
                BlockState headState = level.getBlockState(head);
                if (entity.repairing() && !repairSpace(headState)) {entity.skip();index++;continue;}
                if (!headState.canBeReplaced()) {
                    if (clearable(level, head, headState)) {
                        if (!clear(site,worker,head,tier,builder)) return false;
                        return worked(site, entity, builder, head, index, cells.size());
                    }
                    entity.skip();
                    index++;
                    continue;
                }
            }
            Supply supply = supply(site, entity, material,worker,cells,index);
            if (supply == null) {
                entity.progress(index);
                if (trips.containsKey(worker)) { entity.missing("delivery"); return false; }
                if (worker.inventory().getItems().stream().noneMatch(ItemStack::isEmpty)) {
                    entity.missing("full");
                    return false;
                }
                entity.missing(material.id());
                complain(builder, material);
                return false;
            }
            if (returnToSite(worker,site,entity)) return false;
            BlockState placed = ColonyMaterials.state(supply.stack(), direction);
            if (placed != null && head != null) placed = placed.hasProperty(BedBlock.PART) ? placed.setValue(BedBlock.PART, BedPart.FOOT) : null;
            if (placed == null || !placed.canSurvive(level, pos)) {
                entity.skip();
                index++;
                continue;
            }
            if (crowded(level, pos, placed) || head != null && crowded(level, head, placed)) {
                entity.progress(index);
                if (entity.patient(teen_pro_YT_PATIENCE)) return false;
                entity.skip();
                index++;
                continue;
            }
            if (!supply.available()) return false;
            BlockState oldHead=head==null?null:level.getBlockState(head);
            if (material == BuildMaterial.STAIRS || material == BuildMaterial.FENCE) placed = Block.updateFromNeighbourShapes(placed, level, pos);
            if (!level.setBlock(pos,placed,Block.UPDATE_ALL)) return false;
            if (head!=null && !level.setBlock(head,placed.setValue(BedBlock.PART,BedPart.HEAD),Block.UPDATE_ALL)) {
                level.setBlock(pos,state,Block.UPDATE_CLIENTS|Block.UPDATE_SUPPRESS_DROPS);
                if (oldHead!=null) level.setBlock(head,oldHead,Block.UPDATE_CLIENTS|Block.UPDATE_SUPPRESS_DROPS);
                return false;
            }
            supply.take();
            entity.chosen(material.id(),ColonyMaterials.id(supply.stack()));
            level.playSound(null, pos, placed.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.9F, 0.85F);
            entity.missing(null);
            builder.xp(Skill.CONSTRUCTION, builder.xp(Skill.CONSTRUCTION) + 1);
            return worked(site, entity, builder, pos, index + 1, cells.size());
        }
        entity.progress(index);
        return index >= cells.size() && !(entity.repairing() && entity.tier()>1);
    }

    private boolean worked(Site site, ColonyBlockEntity entity, LifeState builder, BlockPos pos, int index, int total) {
        entity.progress(index);
        entity.rested();
        teen_pro_YT_spots.put(site.colony(), pos.immutable());
        Entity body = teen_pro_YT_service.entity(builder.citizenId());
        if (body instanceof LivingEntity living) {
            living.swing(InteractionHand.MAIN_HAND);
            if (living instanceof Mob mob) mob.getLookControl().setLookAt(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        }
        return index >= total;
    }

    private void complain(LifeState builder, BuildMaterial material) {
        Long last = teen_pro_YT_complaints.get(builder.colonyId());
        if (last != null && teen_pro_YT_tick - last < teen_pro_YT_COMPLAIN_EVERY) return;
        teen_pro_YT_complaints.put(builder.colonyId(), teen_pro_YT_tick);
        teen_pro_YT_service.speak(builder.citizenId(), RichText.of("colonyloom.speech.site_missing", RichText.key(ColonyMaterials.key(material))));
    }

    public static BlockPos planOrigin(BlockPos control,Direction facing,ColonyBlockKind kind) {
        var cell=kind.plan().control();
        return world(control,turns(facing),-cell.x(),0,-cell.z());
    }

    static BlockPos controlAt(BlockPos origin,Direction facing,ColonyBlockKind kind) {
        var cell=kind.plan().control();
        return world(origin,turns(facing),cell.x(),0,cell.z());
    }

    private void complete(Site site, ColonyBlockEntity entity) {
        ServerLevel level = site.level();
        ColonyBlockKind kind = kind(entity.getBlockState());
        if (entity.upgrading()) {
            entity.improve();
            entity.upgradeIron(0);
        }
        entity.stage(ColonyBlockEntity.teen_pro_YT_DONE);
        untape(level, entity);
        teen_pro_YT_dirty = true;
        teen_pro_YT_spots.remove(site.colony());
        if (kind == null) return;
        String name = "block.colonyloom." + kind.id();
        teen_pro_YT_service.life().record(site.colony(), teen_pro_YT_service.gameTime(), Journal.Category.EVENT, RichText.of("colonyloom.journal.built", RichText.key(name)), null);
        level.playSound(null, site.pos(), SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.8F, 1.0F);
        Component message = Component.translatable("screen.colonyloom.site.finished", Component.translatable(name));
        for (ServerPlayer player : level.players())
            if (player.blockPosition().closerThan(site.pos(), teen_pro_YT_NOTICE_RANGE)) player.sendSystemMessage(message);
    }

    private boolean returnToSite(CitizenEntity worker,Site site,ColonyBlockEntity entity) {
        var state=entity.getBlockState();
        var facing=state.getValue(ColonyBlock.teen_pro_YT_FACING);
        var bounds=box(entity.origin(),turns(facing),kind(state).plan(),3);
        if (!bounds.contains(worker.blockPosition()))
            return go(worker,site,stand(site.level(),entity.origin(),facing));
        trips.remove(worker);
        return false;
    }

    private Supply supply(Site site, ColonyBlockEntity entity, BuildMaterial material,CitizenEntity worker,
                          List<BuildCell> cells,int index) {
        if (teen_pro_YT_settings.freeMaterials()) return new Supply(null, 0, new ItemStack(ColonyMaterials.free(material)));
        var inventory=worker.inventory();
        for (int i=0;i<inventory.getContainerSize();i++) {
            var stack=inventory.getItem(i);
            if (ColonyMaterials.matches(material,stack)) return new Supply(inventory,i,stack.copyWithCount(1));
        }
        int batch=1;
        while (batch<16 && index+batch<cells.size() && cells.get(index+batch).material()==material) batch++;
        String preferred = entity.chosen(material.id());
        Supply fallback = null;
        for (Container container : containers(site.level(), site.colony())) {
            if (avoided(worker,container)) continue;
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                ItemStack stack = container.getItem(slot);
                if (!ColonyMaterials.matches(material, stack)) continue;
                Supply found = new Supply(container, slot, stack.copyWithCount(1));
                if (preferred == null || preferred.equals(ColonyMaterials.id(stack))) return fetch(site,worker,found,batch);
                if (fallback == null) fallback = found;
            }
        }
        if (fallback==null) trips.remove(worker);
        return fallback==null?null:fetch(site,worker,fallback,batch);
    }

    private Supply fetch(Site site,CitizenEntity worker,Supply from,int batch) {
        if (from.container() instanceof BlockEntity block && go(worker,site,block.getBlockPos())) return null;
        trips.remove(worker);
        var bag=worker.inventory();
        if (ColonyStock.move(List.of(Store.of(from.container(),from.slot(),from.slot()+1)),List.of(Store.of(bag)),
                s->ItemStack.isSameItemSameComponents(s,from.stack()),batch)==0) return null;
        for (int i=0;i<bag.getContainerSize();i++)
            if (ItemStack.isSameItemSameComponents(bag.getItem(i),from.stack())) return new Supply(bag,i,from.stack());
        return null;
    }

    List<Container> containers(ServerLevel level, UUID colonyId) {
        Stores stores = teen_pro_YT_stores.get(colonyId);
        if (stores == null || teen_pro_YT_tick - stores.tick() >= teen_pro_YT_STORE_REFRESH || teen_pro_YT_tick < stores.tick()) {
            stores = new Stores(teen_pro_YT_tick, scan(level, colonyId));
            teen_pro_YT_stores.put(colonyId, stores);
        }
        List<Container> containers = new ArrayList<>(stores.positions().size());
        for (BlockPos pos : stores.positions())
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof Container container && storage(level.getBlockEntity(pos))) containers.add(container);
        // Independent villages have no player to unload the caravan. Claimed villages draw from actual containers.
        var town=teen_pro_YT_service.registry().colony(colonyId);
        if (town!=null && Campaign.npc(teen_pro_YT_service,town)) containers.addAll(caravans(level,colonyId));
        return containers;
    }

    static List<Container> caravans(ServerLevel level,UUID colonyId) {
        List<Container> stock=new ArrayList<>();
        for (var hall:ColonyBlocks.loaded(level))
            if (colonyId.equals(hall.colony()) && hall.provisions()!=null
                    && kind(hall.getBlockState())==ColonyBlockKind.TOWN_HALL) stock.add(hall.provisions());
        return stock;
    }
    public void restock(UUID colonyId) { teen_pro_YT_stores.remove(colonyId); }

    private static boolean storage(BlockEntity entity) { return entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity; }

    private static List<BlockPos> scan(ServerLevel level, UUID colonyId) {
        List<BlockPos> found = new ArrayList<>();
        for (ColonyBlockEntity entity : ColonyBlocks.loaded(level)) {
            if (!colonyId.equals(entity.colony())) continue;
            BlockState state = entity.getBlockState();
            ColonyBlockKind kind = kind(state);
            if (kind == null) continue;
            boolean source = kind.storage() || kind == ColonyBlockKind.BUILDER_HUT || kind == ColonyBlockKind.TOWN_HALL || entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING;
            if (!source) continue;
            storages(level, entity.origin(), state, found, teen_pro_YT_STORES);
            if (found.size() >= teen_pro_YT_STORES) break;
        }
        return found;
    }

    static void storages(ServerLevel level, BlockPos hut, BlockState state, List<BlockPos> found, int limit) {
        ColonyBlockKind kind = kind(state);
        if (kind == null) return;
        Box box = box(hut, turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)), kind.plan(), teen_pro_YT_STORE_MARGIN);
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                if (found.size() >= limit) return;
                if (storage(entry.getValue()) && box.contains(entry.getKey()) && !found.contains(entry.getKey())) found.add(entry.getKey().immutable());
            }
        }
    }

    static boolean repairSpace(BlockState state) {
        return state.isAir() && state.getFluidState().isEmpty();
    }

    private static Map<BuildMaterial,Integer> remaining(ServerLevel level,ColonyBlockEntity h,BuildPlan plan,int from,Map<BuildMaterial,Integer> placed) {
        Map<BuildMaterial,Integer> result=new EnumMap<>(BuildMaterial.class);
        int facing=turns(h.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING));
        for (int i=0;i<plan.cells().size();i++) {
            BuildCell c=plan.cells().get(i);
            if (c.material()==BuildMaterial.CLEAR || h.repairing() && Renovation.upgraded(plan,c,h.tier())) continue;
            var p=world(h.origin(),facing,c.x(),c.y(),c.z());
            if (level.isOutsideBuildHeight(p) || p.equals(h.getBlockPos())) continue;
            if (level.isLoaded(p)) {
                var old=level.getBlockState(p);
                if (ColonyMaterials.matches(c.material(),old) || Renovation.installed(c,old)) {
                    boolean intact=true;
                    if (c.material()==BuildMaterial.BED) {
                        var head=p.relative(direction(c.facing(),facing));
                        intact=old.hasProperty(BedBlock.PART) && old.getValue(BedBlock.PART)==BedPart.FOOT
                                && level.isLoaded(head) && level.getBlockState(head).is(old.getBlock())
                                && level.getBlockState(head).getValue(BedBlock.PART)==BedPart.HEAD;
                    }
                    if (intact) placed.merge(c.material(),1,Integer::sum);
                    continue;
                }
                if (h.repairing()) {
                    if (!repairSpace(old)) continue;
                    if (c.material()==BuildMaterial.BED) {
                        var head=p.relative(direction(c.facing(),facing));
                        if (level.isLoaded(head) && !repairSpace(level.getBlockState(head))) continue;
                    }
                }
            }
            if (i>=from) result.merge(c.material(),1,Integer::sum);
        }
        return result;
    }

    public Status status(ServerLevel level, ColonyBlockEntity entity) { return status(level,entity,true); }
    Status status(ServerLevel level, ColonyBlockEntity entity,boolean countStock) {
        ColonyBlockKind kind = kind(entity.getBlockState());
        if (kind == null) return new Status(entity.stage(), 0, 0, 0, null, Map.of(), Map.of(),Map.of(),Map.of());
        BuildPlan plan = kind.plan();
        if (entity.upgrading()) return new Status(entity.stage(),entity.progress(),
                Renovation.work(plan,entity.tier()).size()+1,0,null,Map.of(),Map.of(),Map.of(),Map.of());
        int from = entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING ? entity.progress() : 0;
        Map<BuildMaterial,Integer> placed=new EnumMap<>(BuildMaterial.class);
        Map<BuildMaterial,Integer> caravan=new EnumMap<>(BuildMaterial.class);
        Map<BuildMaterial, Integer> needed = entity.stage() == ColonyBlockEntity.teen_pro_YT_DONE ? Map.of() : remaining(level,entity,plan,from,placed);
        Map<BuildMaterial, Integer> stock = new EnumMap<>(BuildMaterial.class);
        if (countStock && entity.stage()!=ColonyBlockEntity.teen_pro_YT_DONE && entity.colony() != null && !teen_pro_YT_settings.freeMaterials()) {
            var materials=plan.materials(0).keySet();
            var all=new java.util.LinkedHashSet<>(containers(level,entity.colony()));
            all.addAll(caravans(level,entity.colony()));
            for (Container container:all) {
                var supplies=container instanceof BlockEntity?stock:caravan;
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    ItemStack stack = container.getItem(slot);
                    if (stack.isEmpty()) continue;
                    for (BuildMaterial material : materials)
                        if (ColonyMaterials.matches(material, stack)) supplies.merge(material, stack.getCount(), Integer::sum);
                }
            }
        }
        BuildMaterial missing = null;
        if (entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING && entity.missing() != null)
            for (BuildMaterial material : BuildMaterial.values()) if (material.id().equals(entity.missing())) missing = material;
        int done = entity.stage() == ColonyBlockEntity.teen_pro_YT_DONE ? plan.blocks() : placed.values().stream().mapToInt(Integer::intValue).sum();
        int total=plan.blocks();
        if (entity.repairing() && entity.tier()>1) {
            for (var c:plan.cells()) if (c.material()!=BuildMaterial.CLEAR && Renovation.upgraded(plan,c,entity.tier())) total--;
            for (int t=1;t<entity.tier();t++) {
                var parts=Renovation.work(plan,t);
                total+=parts.size();
                done+=parts.size()-Renovation.missing(level,entity,t);
            }
        }
        return new Status(entity.stage(), done, total, entity.skipped(), missing, needed, stock,placed,caravan);
    }
}
