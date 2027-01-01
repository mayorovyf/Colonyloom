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

    public record Status(int stage, int done, int total, int skipped, BuildMaterial missing, Map<BuildMaterial, Integer> needed, Map<BuildMaterial, Integer> stock, Map<BuildMaterial,Integer> placed, Map<BuildMaterial,Integer> caravan,
                         Map<BuildMaterial,Integer> carried, Map<BuildMaterial,Integer> unknown) {}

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
        boolean place(java.util.function.BooleanSupplier install) {
            return container==null?install.getAsBoolean():SiteTransfer.place(container,slot,stack,install);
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
        access.entrySet().removeIf(entry->!climb(entry.getKey(),entry.getValue()));
        if (teen_pro_YT_dirty || tick % teen_pro_YT_REFRESH == 0) refresh();
        if (teen_pro_YT_current.isEmpty() || tick % teen_pro_YT_settings.ticksPerBlock() != 0) return;
        Map<UUID,List<Builder>> crews=new HashMap<>();
        for (var state:teen_pro_YT_service.life().states()) {
            var site=teen_pro_YT_current.get(state.colonyId());
            if (site==null) continue;
            var member=activeBuilder(state,site.level());
            if (member==null) continue;
            var team=crews.computeIfAbsent(state.colonyId(),ignored->new ArrayList<>());
            if (team.size()<teen_pro_YT_CREW) team.add(member);
        }
        for (var crew:crews.entrySet()) {
            Site site = teen_pro_YT_current.get(crew.getKey());
            if (site == null || !site.level().isLoaded(site.pos()) || !(site.level().getBlockEntity(site.pos()) instanceof ColonyBlockEntity entity)
                    || entity.stage() != ColonyBlockEntity.teen_pro_YT_BUILDING) {
                teen_pro_YT_dirty = true;
                continue;
            }
            if (entity.paused()) { teen_pro_YT_dirty=true; continue; }
            int initial=entity.progress();
            var team=crew.getValue();
            for (var member:team) {
                var builder=member.state();
                int actions = 1 + builder.level(Skill.CONSTRUCTION) / 8;
                if (builder.experience().quality(colonyloom.core.life.state.SkillTree.BUILD)>.25
                        && (tick/teen_pro_YT_settings.ticksPerBlock())%4==0) actions++;
                boolean finished = false;
                for (int i = 0; i < actions && !finished; i++) finished = act(site,entity,member,team);
                if (finished && !entity.upgrading()) {
                    var plan=kind(entity.getBlockState()).plan();
                    var check=SiteLedger.inspect(site.level(),entity,plan);
                    if (check.firstGap>=0) {
                        entity.progress(check.firstGap);
                        entity.missing(check.unknown.isEmpty()?null:"unloaded");
                        finished=false;
                    }
                }
                if (finished) {
                    if (kind(entity.getBlockState())==ColonyBlockKind.WAREHOUSE)
                        WarehouseChests.join(site.level(),entity.origin(),turns(entity.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING)));
                    complete(site, entity);
                    break;
                }
            }
            if (entity.progress()!=initial) blockedUntil.remove(entity);
            else if (entity.missing()!=null && !working(entity.missing())
                    && blockedUntil.getOrDefault(entity,0L)<=tick) {
                blockedUntil.put(entity,tick+200);
                teen_pro_YT_dirty=true;
            }
        }
    }

    private static boolean working(String status) {
        return switch(status) {
            case "delivery","approach","climb","carried" -> true;
            default -> false;
        };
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
    boolean blockedStore(CitizenEntity worker,BlockPos p) {
        return unreachable.getOrDefault(worker,Map.of()).getOrDefault(p,0L)>teen_pro_YT_tick;
    }
    private BlockPos pickup(Site site,Container from) {
        var level=site.level();
        if (from instanceof BlockEntity block) {
            var pos=block.getBlockPos();
            return !block.isRemoved() && level.isLoaded(pos) && level.getBlockEntity(pos)==block ? pos : null;
        }
        var town=teen_pro_YT_service.registry().colony(site.colony());
        if (town==null || !Campaign.npc(teen_pro_YT_service,town)) return null;
        for (var hall:ColonyBlocks.loaded(level)) {
            if (site.colony().equals(hall.colony()) && !hall.isRemoved() && hall.provisions()==from
                    && kind(hall.getBlockState())==ColonyBlockKind.TOWN_HALL)
                return stand(level,hall.origin(),hall.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING));
        }
        return null;
    }

    private boolean avoided(Site site,CitizenEntity worker,Container from) {
        var pos=pickup(site,from);
        return pos==null || blockedStore(worker,pos);
    }
    static Trip journey(Trip old,BlockPos site,BlockPos target,long tick) {
        return old!=null && old.same(site,target)?old:new Trip(site,target,tick+600);
    }
    private final Map<CitizenEntity,Trip> trips = new java.util.WeakHashMap<>();
    private boolean go(CitizenEntity worker,Site site,BlockPos target) {
        access.remove(worker);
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
            teen_pro_YT_service.minds().routeFailed(worker);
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
            var a=access.get(worker);
            if (a!=null && a.site().equals(current(colonyId))) return a.foot();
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
        var town=teen_pro_YT_service.registry().colony(entity.colony());
        if (town==null || !town.available() || !ColonyGrowth.contains(town.territory(),
                box(entity.origin(),turns(state.getValue(ColonyBlock.teen_pro_YT_FACING)),kind.plan(),0))) return false;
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
    private int builderTier(Site site,CitizenEntity worker) {
        int tier=1;
        for (var hut:ColonyBlocks.loaded(site.level()))
            if (site.colony().equals(hut.colony()) && kind(hut.getBlockState())==ColonyBlockKind.BUILDER_HUT
                    && hut.pinned(worker.citizenId()) && (hut.stage()==ColonyBlockEntity.teen_pro_YT_DONE || hut.upgrading())) tier=Math.max(tier,hut.tier());
        return tier;
    }

    private List<Store> sources(Site site) {
        return containers(site.level(),site.colony()).stream().map(Store::of).toList();
    }

    private record ToolTrip(BlockPos site,BlockState block) {}
    private final Map<CitizenEntity,ToolTrip> tools=new java.util.WeakHashMap<>();
    private ItemStack selectTool(Site site,CitizenEntity worker,BlockState state,int tier) {
        var tool=WorkerGear.tool(worker,List.of(),
                s->s.getDestroySpeed(state)>1F && (!state.requiresCorrectToolForDrops() || s.isCorrectToolForDrops(state)),tier);
        if (tool.isEmpty() && state.requiresCorrectToolForDrops() && !teen_pro_YT_settings.freeMaterials())
            tools.put(worker,new ToolTrip(site.pos(),state));
        return tool;
    }
    private boolean collectTool(Site site,CitizenEntity worker,LifeState builder,int tier) {
        var trip=tools.get(worker);
        if (trip==null) return false;
        if (!trip.site().equals(site.pos()) || !selectTool(site,worker,trip.block(),tier).isEmpty()) {
            tools.remove(worker);
            return false;
        }
        for (var stock:sources(site)) {
            var bin=stock.container();
            if (avoided(site,worker,bin)) continue;
            for (int slot=stock.from();slot<stock.to();slot++) {
                var stack=bin.getItem(slot);
                if (stack.isEmpty() || WorkerGear.rank(stack)>tier || !stack.isCorrectToolForDrops(trip.block())
                        || stack.getDestroySpeed(trip.block())<=1F) continue;
                if (fetch(site,worker,new Supply(bin,slot,stack.copyWithCount(1)),1)!=null) tools.remove(worker);
                return true;
            }
        }
        tools.remove(worker);
        teen_pro_YT_service.jobs().supply().toolOrder(builder.colonyId(),builder.citizenId(),trip.block(),tier,teen_pro_YT_tick);
        waitForTool(builder,trip.block());
        return false;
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
        if (level.getBlockEntity(site.pos()) instanceof ColonyBlockEntity e && !positionFor(site,e,worker,pos,null)) return false;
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

    private boolean deliverIron(Site site,ColonyBlockEntity hut,CitizenEntity worker,List<Builder> team) {
        if (teen_pro_YT_settings.freeMaterials()) return !returnToSite(worker,site,hut);
        int cost=hut.upgradeIron();
        int remaining=cost;
        var delivered=new ArrayList<Store>();
        var bounds=box(hut.origin(),turns(hut.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING)),
                kind(hut.getBlockState()).plan(),3);
        for (var member:team) {
            var actor=member.worker();
            var bag=actor.inventory();
            remaining-=bag.countItem(Items.IRON_INGOT);
            if (bounds.contains(actor.blockPosition())) delivered.add(Store.of(bag));
        }
        if (remaining>0) {
            for (var bin:containers(site.level(),site.colony())) {
                if (avoided(site,worker,bin)) continue;
                var source=find(bin,Items.IRON_INGOT);
                if (source==null) continue;
                var got=fetch(site,worker,source,remaining);
                hut.missing(got==null && !trips.containsKey(worker)?"full":"delivery");
                return false;
            }
            trips.remove(worker);
            hut.missing("iron_ingot");
            return false;
        }
        if (returnToSite(worker,site,hut)) {hut.missing("delivery");return false;}
        if (ColonyStock.take(delivered,List.of(ColonyStock.Need.of(Items.IRON_INGOT,cost)))) return true;
        hut.missing("carried");
        return false;
    }

    private boolean renovate(Site site,ColonyBlockEntity entity,LifeState builder,CitizenEntity worker,
                             ColonyBlockKind kind,int turns,int tier,List<Builder> team) {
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
            return deliverIron(site,entity,worker,team);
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
                if (avoided(site,worker,chest)) continue;
                for (int i=0;i<chest.getContainerSize();i++) if (chest.getItem(i).is(material)) {
                    available=new Supply(chest,i,chest.getItem(i).copyWithCount(1));
                    break;
                }
                if (available!=null) break;
            }
            if (available==null || fetch(site,worker,available,Math.min(16,Renovation.missing(level,entity,part.tier())))==null) {
                if (available==null) trips.remove(worker);
                entity.missing(trips.containsKey(worker)?"delivery":repair?"detail"+part.tier():"masonry");
                return false;
            }
        }
        if (!positionFor(site,entity,worker,pos,null)) return false;
        var next=ColonyMaterials.state(new ItemStack(material),Direction.NORTH);
        if (next==null || crowded(level,pos,next)) return false;
        var loot=old.canBeReplaced() || teen_pro_YT_settings.freeMaterials() ? List.<ItemStack>of()
                : Block.getDrops(old,level,pos,null,worker,tool);
        Supply payment=teen_pro_YT_settings.freeMaterials()?new Supply(null,0,new ItemStack(material)):find(bag,material);
        if (payment==null || !payment.place(()->level.setBlock(pos,next,Block.UPDATE_ALL))) return false;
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

    private boolean act(Site site,ColonyBlockEntity entity,Builder member,List<Builder> team) {
        var builder=member.state();
        var worker=member.worker();
        ServerLevel level = site.level();
        BlockPos hut = entity.origin();
        BlockState hutState = entity.getBlockState();
        ColonyBlockKind kind = kind(hutState);
        if (kind == null) return false;
        int turns = turns(hutState.getValue(ColonyBlock.teen_pro_YT_FACING));
        int tier=builderTier(site,worker);
        if (teen_pro_YT_tick>=nextGear.getOrDefault(worker,0L)) {
            nextGear.put(worker,teen_pro_YT_tick+200);
            WorkerGear.armor(worker,sources(site).stream().filter(s->s.container() instanceof BlockEntity b
                    && b.getBlockPos().distToCenterSqr(worker.position())<=12 && ResidentRoute.clear(worker,b.getBlockPos(),worker.getEyePosition())).toList(),tier);
        }
        if (collectTool(site,worker,builder,tier)) return false;
        if (entity.upgrading()) return renovate(site,entity,builder,worker,kind,turns,tier,team);
        List<BuildCell> cells = kind.plan().cells();
        int index = entity.progress();
        if (entity.repairing() && entity.tier()>1 && index>=cells.size())
            return renovate(site,entity,builder,worker,kind,turns,tier,team);
        for (int skips = 0; index < cells.size() && skips < teen_pro_YT_SKIPS; skips++) {
            BuildCell cell = cells.get(index);
            BlockPos pos = world(hut, turns, cell.x(), cell.y(), cell.z());
            if (pos.equals(entity.getBlockPos())) { index++; continue; }
            if (level.isOutsideBuildHeight(pos)) {
                if (cell.material()==BuildMaterial.CLEAR) {index++; continue;}
                return waitAt(entity,index,"height");
            }
            if (!level.isLoaded(pos)) return waitAt(entity,index,"unloaded");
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
            if (SiteLedger.installed(level,pos,cell,turns)) { index++; continue; }
            if (entity.repairing() && !repairSpace(state)) {entity.skip();index++;continue;}
            if (!state.canBeReplaced()) {
                if (clearable(level, pos, state)) {
                    if (!clear(site,worker,pos,tier,builder)) return false;
                    return worked(site, entity, builder, pos, index, cells.size());
                }
                return waitAt(entity,index,"blocked");
            }
            Direction direction = direction(cell.facing(), turns);
            BlockPos head = material == BuildMaterial.BED ? pos.relative(direction) : null;
            if (head != null) {
                if (!level.isLoaded(head)) return waitAt(entity,index,"unloaded");
                BlockState headState = level.getBlockState(head);
                if (entity.repairing() && !repairSpace(headState)) {entity.skip();index++;continue;}
                if (!headState.canBeReplaced()) {
                    if (clearable(level, head, headState)) {
                        if (!clear(site,worker,head,tier,builder)) return false;
                        return worked(site, entity, builder, head, index, cells.size());
                    }
                    return waitAt(entity,index,"blocked");
                }
            }
            if (overlaps(worker,pos,head)) {
                positionFor(site,entity,worker,pos,head);
                entity.progress(index);
                return false;
            }
            int enRoute=0;
            for (var other:team) if (other.worker()!=worker)
                for (var stack:other.worker().inventory().getItems())
                    if (ColonyMaterials.matches(material,stack)) enRoute+=stack.getCount();
            Supply supply=supply(site,entity,material,worker,cells,index,enRoute);
            if (supply == null) {
                entity.progress(index);
                if (trips.containsKey(worker)) { entity.missing("delivery"); return false; }
                if (enRoute>0) {entity.missing("carried");return false;}
                if (anotherTask(site,entity,team,cells,index,turns)) return false;
                if (worker.inventory().getItems().stream().noneMatch(ItemStack::isEmpty)) {
                    for (var bin:containers(level,site.colony())) {
                        for (int slot=0;slot<bin.getContainerSize();slot++) {
                            var stack=bin.getItem(slot);
                            if (ColonyMaterials.matches(material,stack) && ColonyStock.room(List.of(Store.of(worker.inventory())),stack)==0) {
                                entity.missing("full");
                                return false;
                            }
                        }
                    }
                }
                entity.missing(material.id());
                complain(builder, material);
                return false;
            }
            if (!positionFor(site,entity,worker,pos,head)) {entity.progress(index);return false;}
            BlockState placed = ColonyMaterials.state(supply.stack(), direction);
            if (placed != null && head != null) placed = placed.hasProperty(BedBlock.PART) ? placed.setValue(BedBlock.PART, BedPart.FOOT) : null;
            if (placed == null || !placed.canSurvive(level, pos)) {
                var check=SiteLedger.inspect(level,entity,kind.plan());
                return waitAt(entity,check.firstGap>=0 && check.firstGap<index?check.firstGap:index,"support");
            }
            if (crowded(level, pos, placed) || head != null && crowded(level, head, placed)) {
                return waitAt(entity,index,"occupied");
            }
            BlockState oldHead=head==null?null:level.getBlockState(head);
            if (material == BuildMaterial.STAIRS || material == BuildMaterial.FENCE) placed = Block.updateFromNeighbourShapes(placed, level, pos);
            var next=placed;
            if (!supply.place(()->{
                if (!level.setBlock(pos,next,Block.UPDATE_ALL)) return false;
                if (head==null || level.setBlock(head,next.setValue(BedBlock.PART,BedPart.HEAD),Block.UPDATE_ALL)) return true;
                level.setBlock(pos,state,Block.UPDATE_CLIENTS|Block.UPDATE_SUPPRESS_DROPS);
                level.setBlock(head,oldHead,Block.UPDATE_CLIENTS|Block.UPDATE_SUPPRESS_DROPS);
                return false;
            })) return false;
            teen_pro_YT_service.minds().success(builder,colonyloom.core.life.state.SkillTree.BUILD,Skill.CONSTRUCTION);
            entity.chosen(material.id(),ColonyMaterials.id(supply.stack()));
            level.playSound(null, pos, placed.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.9F, 0.85F);
            entity.missing(null);
            builder.xp(Skill.CONSTRUCTION, builder.xp(Skill.CONSTRUCTION) + 1);
            return worked(site, entity, builder, pos, index + 1, cells.size());
        }
        entity.progress(index);
        return index >= cells.size() && !(entity.repairing() && entity.tier()>1);
    }

    private final Map<ColonyBlockEntity,Long> nextSearch=new java.util.WeakHashMap<>();

    private boolean anotherTask(Site site,ColonyBlockEntity hut,List<Builder> crew,List<BuildCell> cells,int index,int turns) {
        if (nextSearch.getOrDefault(hut,0L)>teen_pro_YT_tick) return false;
        nextSearch.put(hut,teen_pro_YT_tick+40);
        var level=site.level();
        var plan=kind(hut.getBlockState()).plan();
        var available=new EnumMap<BuildMaterial,Integer>(BuildMaterial.class);
        var wanted=plan.materials(0).keySet();
        for (var member:crew) tally(member.worker().inventory(),available,wanted);
        for (var bin:containers(level,site.colony()))
            if (crew.stream().anyMatch(member->!avoided(site,member.worker(),bin))) tally(bin,available,wanted);
        var waiting=cells.get(index);
        available.remove(waiting.material());
        if (available.isEmpty()) return false;
        for (int i=0;i<cells.size();i++) {
            var c=cells.get(i);
            if (c.y()>waiting.y() || !available.containsKey(c.material()) || c.material()==BuildMaterial.BED
                    || hut.repairing() && Renovation.upgraded(plan,c,hut.tier())) continue;
            var at=world(hut.origin(),turns,c.x(),c.y(),c.z());
            if (at.equals(hut.getBlockPos()) || !level.isLoaded(at) || !repairSpace(level.getBlockState(at))
                    || level.isOutsideBuildHeight(at) || c.y()>=0 && !level.getBlockState(at.below()).isFaceSturdy(level,at.below(),Direction.UP)
                    || !level.getEntitiesOfClass(LivingEntity.class,new AABB(at)).isEmpty()) continue;
            // The final world audit revisits every deferred cell, including after a save and reload.
            hut.progress(i);
            hut.missing(null);
            return true;
        }
        return false;
    }

    private static boolean waitAt(ColonyBlockEntity entity,int index,String reason) {
        if (entity.progress()!=index) entity.progress(index);
        entity.missing(reason);
        return false;
    }

    private boolean worked(Site site, ColonyBlockEntity entity, LifeState builder, BlockPos pos, int index, int total) {
        entity.progress(index);
        entity.rested();
        teen_pro_YT_spots.put(site.colony(), pos.immutable());
        Entity body = teen_pro_YT_service.entity(builder.citizenId());
        if (body instanceof LivingEntity living) {
            if (Boolean.getBoolean("colonyloom.traceConstruction"))
                com.mojang.logging.LogUtils.getLogger().info("Builder {} worked at {} eyeDistance={}",builder.citizenId(),pos,
                        living.getEyePosition().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(pos)));
            living.swing(InteractionHand.MAIN_HAND,true);
            var state=site.level().getBlockState(pos);
            if (!state.isAir()) site.level().sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                    net.minecraft.core.particles.ParticleTypes.BLOCK,state),pos.getX()+.5,pos.getY()+.8,pos.getZ()+.5,5,.23,.16,.23,.025);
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
        if (!entity.repairing() && !entity.upgrading()) ColonyGrowth.complete(teen_pro_YT_service,level,entity);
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

    private record Access(BlockPos site,BlockPos target,BlockPos foot,int lift,long deadline) {}
    private final Map<CitizenEntity,Access> access=new java.util.WeakHashMap<>();
    static boolean withinReach(net.minecraft.world.phys.Vec3 eyes,BlockPos block) {
        return eyes.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(block))<=25.0;
    }
    private boolean climb(CitizenEntity worker,Access job) {
        if (job.deadline()<=teen_pro_YT_tick) {
            var skip=unreachable.computeIfAbsent(worker,k->new HashMap<>());
            skip.values().removeIf(t->t<=teen_pro_YT_tick);
            skip.put(job.foot(),teen_pro_YT_tick+400);
            return false;
        }
        if (!worker.isAlive() || worker.isQuarantined() || worker.isSleeping() || worker.survival().active()
                || trips.containsKey(worker)
                || !(worker.level() instanceof ServerLevel level) || !level.isLoaded(job.site())
                || !(level.getBlockEntity(job.site()) instanceof ColonyBlockEntity hut)
                || hut.paused() || hut.stage()!=ColonyBlockEntity.teen_pro_YT_BUILDING
                || !job.site().equals(current(hut.colony())) || ColonyBlocks.rig==null) return false;
        var resident=teen_pro_YT_service.life().byBody(worker.citizenId());
        if (resident==null || resident.activity()==null || !resident.activity().performing()
                || !LifeIds.teen_pro_YT_WORK_SITE.equals(resident.activity().activityId())) return false;
        if (job.lift()==0) return true;
        var foot=job.foot();
        if (Math.hypot(worker.getX()-foot.getX()-.5,worker.getZ()-foot.getZ()-.5)>.74) return true;
        var rig=ColonyBlocks.rig.get();
        int high=Math.clamp((int)Math.floor(worker.getY()-foot.getY())+1,0,job.lift());
        for (int i=0;i<=high;i++) {
            var next=foot.above(i);
            var old=level.getBlockState(next);
            if (old.is(rig)) continue;
            if (!old.isAir() || !withinReach(worker.getEyePosition(),next) || !level.setBlockAndUpdate(next,rig.defaultBlockState())) return false;
            level.scheduleTick(next,rig,80);
            worker.swing(InteractionHand.MAIN_HAND);
            break;
        }
        worker.getNavigation().stop();
        worker.setDeltaMovement((foot.getX()+.5-worker.getX())*.25,
                Math.clamp((foot.getY()+job.lift()+.08-worker.getY())*.35,-.12,.19),(foot.getZ()+.5-worker.getZ())*.25);
        worker.fallDistance=0;
        return true;
    }

    private static boolean overlaps(CitizenEntity worker,BlockPos target,BlockPos head) {
        var body=worker.getBoundingBox();
        return body.intersects(new AABB(target)) || head!=null && body.intersects(new AABB(head));
    }

    private boolean positionFor(Site site,ColonyBlockEntity hut,CitizenEntity worker,BlockPos target,BlockPos head) {
        if (withinReach(worker.getEyePosition(),target) && (head==null || withinReach(worker.getEyePosition(),head))
                && !overlaps(worker,target,head)) {
            trips.remove(worker);
            access.remove(worker);
            return true;
        }
        trips.remove(worker);
        var known=access.get(worker);
        if (known!=null && known.site().equals(site.pos()) && known.target().equals(target) && known.deadline()>teen_pro_YT_tick) return false;
        var level=site.level();
        var town=teen_pro_YT_service.colony(site.colony());
        if (town==null) return false;
        var area=town.territory();
        var skip=unreachable.getOrDefault(worker,Map.of());
        double best=Double.MAX_VALUE;
        Access chosen=null;
        int base=hut.origin().getY();
        for (int dx=-4;dx<=4;dx++) for (int dz=-4;dz<=4;dz++) {
            if (dx*dx+dz*dz>16 || dx==0 && dz==0) continue;
            int x=target.getX()+dx,z=target.getZ()+dz;
            if (x<area.minX() || x>area.maxX() || z<area.minZ() || z>area.maxZ()) continue;
            for (int dy:new int[]{0,1,-1,2,-2}) {
                var feet=new BlockPos(x,base+dy,z);
                if (skip.getOrDefault(feet,0L)>teen_pro_YT_tick || !ResidentRoute.safe(worker,feet)
                        || head!=null && x==head.getX() && z==head.getZ()) continue;
                if (overlaps(worker,target,head) && Math.hypot(worker.getX()-x-.5,worker.getZ()-z-.5)<.85) continue;
                var eyes=net.minecraft.world.phys.Vec3.atBottomCenterOf(feet).add(0,worker.getEyeHeight(),0);
                int rise=0;
                while (rise<20 && (!withinReach(eyes.add(0,rise,0),target)
                        || head!=null && !withinReach(eyes.add(0,rise,0),head))) rise++;
                if (rise>=20) continue;
                double score=worker.distanceToSqr(x+.5,feet.getY(),z+.5)+rise*30+dx*dx+dz*dz;
                if (score>=best) continue;
                boolean clear=true;
                for (int j=0;j<=rise+1 && rise>0;j++) {
                    var state=level.getBlockState(feet.above(j));
                    if (!state.isAir() && !(state.getBlock() instanceof colonyloom.minecraft.life.block.BuilderRig)) {clear=false;break;}
                }
                if (!clear) continue;
                best=score;
                chosen=new Access(site.pos(),target,feet,rise,teen_pro_YT_tick+180);
            }
        }
        if (chosen==null) {
            access.remove(worker);
            hut.missing("access");
        } else {
            access.put(worker,chosen);
            hut.missing(chosen.lift()>0?"climb":"approach");
            var state=teen_pro_YT_service.life().byBody(worker.citizenId());
            if (state!=null) teen_pro_YT_service.hurry(state.citizenId());
        }
        return false;
    }
    boolean exactApproach(Mob worker) {return access.containsKey(worker);}
    private boolean returnToSite(CitizenEntity worker,Site site,ColonyBlockEntity entity) {
        var state=entity.getBlockState();
        var facing=state.getValue(ColonyBlock.teen_pro_YT_FACING);
        var bounds=box(entity.origin(),turns(facing),kind(state).plan(),3);
        if (!bounds.contains(worker.blockPosition()))
            return go(worker,site,stand(site.level(),entity.origin(),facing));
        trips.remove(worker);
        return false;
    }

    private record Source(BlockPos site,BlockPos pos,BuildMaterial material,String preferred,int slot,long until) {}
    private final Map<CitizenEntity,Source> preferredStock=new java.util.WeakHashMap<>();
    private Supply supply(Site site, ColonyBlockEntity entity, BuildMaterial material,CitizenEntity worker,
                          List<BuildCell> cells,int index,int enRoute) {
        if (teen_pro_YT_settings.freeMaterials()) return new Supply(null, 0, new ItemStack(ColonyMaterials.free(material)));
        var inventory=worker.inventory();
        for (int i=0;i<inventory.getContainerSize();i++) {
            var stack=inventory.getItem(i);
            if (ColonyMaterials.matches(material,stack)) return new Supply(inventory,i,stack.copyWithCount(1));
        }
        int batch=1;
        int turns=turns(entity.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING));
        for (int i=index+1;i<Math.min(cells.size(),index+16);i++) {
            var cell=cells.get(i);
            if (cell.material()!=material) break;
            var at=world(entity.origin(),turns,cell.x(),cell.y(),cell.z());
            if (!site.level().isLoaded(at) || at.equals(entity.getBlockPos())) continue;
            if (entity.repairing() && (Renovation.upgraded(kind(entity.getBlockState()).plan(),cell,entity.tier())
                    || !repairSpace(site.level().getBlockState(at)))) continue;
            if (!SiteLedger.installed(site.level(),at,cell,turns)) batch++;
        }
        batch-=enRoute;
        if (batch<=0) {trips.remove(worker);return null;}
        String preferred = entity.chosen(material.id());
        var known=preferredStock.get(worker);
        if (known!=null && known.until()>teen_pro_YT_tick && known.site().equals(site.pos())
                && known.material()==material && java.util.Objects.equals(preferred,known.preferred())
                && !blockedStore(worker,known.pos()) && site.level().isLoaded(known.pos())
                && site.level().getBlockEntity(known.pos()) instanceof Container bin
                && storage(site.level().getBlockEntity(known.pos())) && known.slot()<bin.getContainerSize()
                && containers(site.level(),site.colony()).contains(bin)) {
            var stack=bin.getItem(known.slot());
            if (ColonyMaterials.matches(material,stack))
                return fetch(site,worker,new Supply(bin,known.slot(),stack.copyWithCount(1)),batch);
        }
        preferredStock.remove(worker);
        Supply fallback = null;
        double nearest=Double.MAX_VALUE;
        for (Container container : containers(site.level(), site.colony())) {
            var at=pickup(site,container);
            if (at==null || blockedStore(worker,at)) continue;
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                ItemStack stack = container.getItem(slot);
                if (!ColonyMaterials.matches(material, stack)) continue;
                Supply found = new Supply(container, slot, stack.copyWithCount(1));
                double distance=at.distSqr(worker.blockPosition());
                if (preferred!=null && !preferred.equals(ColonyMaterials.id(stack))) distance+=256;
                if (distance<nearest) {fallback=found;nearest=distance;}
                break;
            }
        }
        if (fallback==null) trips.remove(worker);
        else if (fallback.container() instanceof BlockEntity block)
            preferredStock.put(worker,new Source(site.pos(),block.getBlockPos(),material,preferred,fallback.slot(),teen_pro_YT_tick+80));
        return fallback==null?null:fetch(site,worker,fallback,batch);
    }

    private static Supply find(Container bin,net.minecraft.world.item.Item item) {
        for (int i=0;i<bin.getContainerSize();i++) {
            var stack=bin.getItem(i);
            if (stack.is(item)) return new Supply(bin,i,stack.copyWithCount(1));
        }
        return null;
    }

    private void unload(Site site,CitizenEntity worker,ItemStack wanted) {
        var bag=worker.inventory();
        var bins=containers(site.level(),site.colony());
        int selected=-1;
        BlockPos target=null;
        Container dest=null;
        double best=Double.MAX_VALUE;
        for (int i=0;i<bag.getContainerSize();i++) {
            var stack=bag.getItem(i);
            if (!(stack.getItem() instanceof net.minecraft.world.item.BlockItem) || !stack.isStackable()
                    || stack.is(wanted.getItem())) continue;
            boolean material=false;
            for (var m:BuildMaterial.values()) if (ColonyMaterials.matches(m,stack)) { material=true; break; }
            for (var bin:bins) {
                if (!(bin instanceof BlockEntity block) || blockedStore(worker,block.getBlockPos())) continue;
                double score=worker.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(block.getBlockPos()))+(material?1.0E8:0);
                if (score>=best || ColonyStock.room(List.of(Store.of(bin)),stack)<stack.getCount()) continue;
                best=score;
                selected=i;
                target=block.getBlockPos();
                dest=bin;
            }
        }
        if (selected<0) {trips.remove(worker);return;}
        if (go(worker,site,target)) return;
        var stack=bag.getItem(selected);
        SiteTransfer.transfer(bag,selected,stack.copyWithCount(1),dest,stack.getCount());
    }

    private Supply fetch(Site site,CitizenEntity worker,Supply from,int batch) {
        var at=pickup(site,from.container());
        if (at==null || blockedStore(worker,at)) {trips.remove(worker);return null;}
        var bag=worker.inventory();
        if (ColonyStock.room(List.of(Store.of(bag)),from.stack())==0) {
            unload(site,worker,from.stack());
            return null;
        }
        if (go(worker,site,at)) return null;
        trips.remove(worker);
        if (SiteTransfer.transfer(from.container(),from.slot(),from.stack(),bag,batch)==0) return null;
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
    // Take at most one loaf. Nutrition is still committed by the normal food work order.
    void takeMeal(ServerLevel level,UUID colony,CitizenEntity citizen) {
        for (var stock:containers(level,colony)) {
            if (!(stock instanceof BlockEntity block) || block.getBlockPos().distToCenterSqr(citizen.getEyePosition())>9
                    || !ResidentRoute.clear(citizen,block.getBlockPos(),citizen.getEyePosition())) continue;
            if (ColonyStock.move(List.of(Store.of(stock)),List.of(Store.of(citizen.inventory())),
                    s->s.is(net.minecraft.world.item.Items.BREAD),1)>0) {
                citizen.swing(InteractionHand.MAIN_HAND,true);
                return;
            }
        }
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
            boolean source = kind==ColonyBlockKind.RESIDENCE || kind.storage() || kind == ColonyBlockKind.BUILDER_HUT || kind == ColonyBlockKind.TOWN_HALL || entity.stage() == ColonyBlockEntity.teen_pro_YT_BUILDING;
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

    private record Builder(LifeState state,CitizenEntity worker) {}

    private Builder activeBuilder(LifeState state,ServerLevel level) {
        Activity activity=state.activity();
        if (state.deceased() || state.body()==null || activity==null || !activity.performing()
                || !LifeIds.teen_pro_YT_WORK_SITE.equals(activity.activityId())) return null;
        var citizen=teen_pro_YT_service.registry().findCitizen(state.body()).orElse(null);
        if (citizen==null || !LifeIds.teen_pro_YT_BUILDER.equals(citizen.professionId())) return null;
        if (!(teen_pro_YT_service.entity(state.citizenId()) instanceof CitizenEntity worker)
                || worker.level()!=level || !worker.isAlive() || worker.isSleeping() || worker.isQuarantined()
                || worker.survival().active() || teen_pro_YT_service.campaign().deployed(worker.getUUID())) return null;
        return new Builder(state,worker);
    }

    List<Store> carriers(ServerLevel level,UUID colony) {
        Site site=teen_pro_YT_current.get(colony);
        if (site==null || site.level()!=level) return List.of();
        var result=new ArrayList<Store>();
        for (var state:teen_pro_YT_service.life().states()) {
            if (!colony.equals(state.colonyId())) continue;
            var member=activeBuilder(state,level);
            if (member!=null) result.add(Store.of(member.worker().inventory()));
            if (result.size()==teen_pro_YT_CREW) break;
        }
        return result;
    }

    List<Store> carriers(ServerLevel level,ColonyBlockEntity hut) {
        if (hut.colony()==null || hut.paused() || !hut.getBlockPos().equals(current(hut.colony()))) return List.of();
        return carriers(level,hut.colony());
    }

    private static void tally(Container bin,Map<BuildMaterial,Integer> result,java.util.Set<BuildMaterial> materials) {
        for (int i=0;i<bin.getContainerSize();i++) {
            var stack=bin.getItem(i);
            if (stack.isEmpty()) continue;
            for (var material:materials) if (ColonyMaterials.matches(material,stack)) {
                result.merge(material,stack.getCount(),Integer::sum);
                break;
            }
        }
    }

    public Status status(ServerLevel level, ColonyBlockEntity entity) { return status(level,entity,true); }
    Status status(ServerLevel level, ColonyBlockEntity entity,boolean countStock) {
        var kind=kind(entity.getBlockState());
        if (kind==null || entity.upgrading() || entity.stage()==ColonyBlockEntity.teen_pro_YT_DONE) {
            int total=kind==null?0:kind.plan().blocks(),done=total;
            if (kind!=null && entity.upgrading()) {
                total=Renovation.work(kind.plan(),entity.tier()).size()+1;
                done=total-1-Renovation.missing(level,entity,entity.tier());
            }
            return new Status(entity.stage(),done,total,0,null,Map.of(),Map.of(),Map.of(),Map.of(),Map.of(),Map.of());
        }
        var actual=SiteLedger.inspect(level,entity,kind.plan());
        var stock=new EnumMap<BuildMaterial,Integer>(BuildMaterial.class);
        var cargo=new EnumMap<BuildMaterial,Integer>(BuildMaterial.class);
        var carried=new EnumMap<BuildMaterial,Integer>(BuildMaterial.class);
        if (countStock && entity.colony()!=null && !teen_pro_YT_settings.freeMaterials()) {
            var materials=kind.plan().materials(0).keySet();
            for (var bin:containers(level,entity.colony()))
                if (bin instanceof BlockEntity) tally(bin,stock,materials);
            for (var bin:caravans(level,entity.colony())) tally(bin,cargo,materials);
            for (var store:carriers(level,entity)) tally(store.container(),carried,materials);
        }
        BuildMaterial missing=null;
        if (entity.stage()==ColonyBlockEntity.teen_pro_YT_BUILDING && entity.missing()!=null)
            for (var m:BuildMaterial.values()) if (m.id().equals(entity.missing()) && actual.needed.containsKey(m)) missing=m;
        return new Status(entity.stage(),actual.done,actual.total,entity.skipped(),missing,actual.needed,
                stock,actual.placed,cargo,carried,actual.unknown);
    }
}
