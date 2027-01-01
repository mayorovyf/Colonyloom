package colonyloom.minecraft.life;

import colonyloom.core.citizen.CitizenRecord;
import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.life.state.Records.Activity;
import colonyloom.gameplay.life.Job;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.block.ColonyBlock;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.block.ColonyBlocks;
import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

public final class ColonyJobs {
    public enum Reach { HERE, MOVING, FAR }

    record Post(ServerLevel level, BlockPos pos, ColonyBlockKind kind, int turns, UUID colony, Job job, BlockPos door, List<BlockPos> chests) {}

    record Stump(List<BlockPos> roots, long due, int visits, Item sapling) {}

    static final class Shift {
        long nextGear, nextRefit;
        private BlockPos teen_pro_YT_goal, teen_pro_YT_spot, teen_pro_YT_station;
        private long teen_pro_YT_since, teen_pro_YT_next, teen_pro_YT_rest, teen_pro_YT_spoke = Long.MIN_VALUE, teen_pro_YT_idle = -1, teen_pro_YT_timer, teen_pro_YT_hold;
        private long teen_pro_YT_ringAt = Long.MIN_VALUE;
        private int teen_pro_YT_step, teen_pro_YT_cursor;
        private String teen_pro_YT_status = "";
        private Object teen_pro_YT_task;
        private List<BlockPos> teen_pro_YT_ring = List.of();
        private final ArrayDeque<BlockPos> teen_pro_YT_queue = new ArrayDeque<>();
        private final List<Stump> teen_pro_YT_stumps = new ArrayList<>();
        private final Set<Long> teen_pro_YT_avoided = new HashSet<>();
        private final Map<UUID, Long> teen_pro_YT_tended = new HashMap<>();

        BlockPos goal() { return teen_pro_YT_goal; }
        BlockPos spot() { return teen_pro_YT_spot; }
        long since() { return teen_pro_YT_since; }
        BlockPos station() { return teen_pro_YT_station; }
        void station(BlockPos station) { teen_pro_YT_station = station; }
        long next() { return teen_pro_YT_next; }
        void next(long tick) { teen_pro_YT_next = tick; }
        long rest() { return teen_pro_YT_rest; }
        long timer() { return teen_pro_YT_timer; }
        void timer(long tick) { teen_pro_YT_timer = tick; }
        long hold() { return teen_pro_YT_hold; }
        void hold(long tick) { teen_pro_YT_hold = tick; }
        int step() { return teen_pro_YT_step; }
        void step(int step) { teen_pro_YT_step = step; }
        int cursor() { return teen_pro_YT_cursor; }
        void cursor(int cursor) { teen_pro_YT_cursor = Math.max(0, cursor); }
        String status() { return teen_pro_YT_status; }
        void status(String status) { teen_pro_YT_status = status == null ? "" : status; }
        Object task() { return teen_pro_YT_task; }
        void task(Object task) { teen_pro_YT_task = task; }
        ArrayDeque<BlockPos> queue() { return teen_pro_YT_queue; }
        List<Stump> stumps() { return teen_pro_YT_stumps; }

        List<BlockPos> ring(long tick) { return tick - teen_pro_YT_ringAt < teen_pro_YT_RING_EVERY && tick >= teen_pro_YT_ringAt ? teen_pro_YT_ring : null; }

        void ring(List<BlockPos> ring, long tick) {
            teen_pro_YT_ring = List.copyOf(ring);
            teen_pro_YT_ringAt = tick;
        }

        boolean tended(UUID animal, long tick, int every) {
            Long last = teen_pro_YT_tended.get(animal);
            return last != null && tick - last < every && tick >= last;
        }

        void tend(UUID animal, long tick) {
            if (teen_pro_YT_tended.size() >= teen_pro_YT_TENDED) teen_pro_YT_tended.clear();
            teen_pro_YT_tended.put(animal, tick);
        }

        boolean avoided(BlockPos pos) { return teen_pro_YT_avoided.contains(pos.asLong()); }

        void avoid(BlockPos pos) {
            if (teen_pro_YT_avoided.size() >= teen_pro_YT_AVOIDED) teen_pro_YT_avoided.clear();
            teen_pro_YT_avoided.add(pos.asLong());
        }

        void head(BlockPos goal, BlockPos spot, long tick) {
            teen_pro_YT_goal = goal;
            teen_pro_YT_spot = spot;
            teen_pro_YT_since = tick;
        }

        boolean mayComplain(long tick) {
            if (teen_pro_YT_spoke != Long.MIN_VALUE && tick - teen_pro_YT_spoke < teen_pro_YT_SPEAK_EVERY && tick >= teen_pro_YT_spoke) return false;
            teen_pro_YT_spoke = tick;
            return true;
        }

        void busy() { teen_pro_YT_idle = -1; }

        void idle(long tick) {
            if (teen_pro_YT_idle < 0 || tick < teen_pro_YT_idle) teen_pro_YT_idle = tick;
            if (tick - teen_pro_YT_idle < teen_pro_YT_IDLE_LIMIT) return;
            teen_pro_YT_idle = -1;
            teen_pro_YT_rest = tick + teen_pro_YT_BREAK;
            teen_pro_YT_avoided.clear();
            teen_pro_YT_step = 0;
            away();
        }

        void away() {
            teen_pro_YT_goal = null;
            teen_pro_YT_spot = null;
        }

        void reset() {
            away();
            teen_pro_YT_task = null;
            teen_pro_YT_timer = 0;
            teen_pro_YT_step = 0;
            teen_pro_YT_queue.clear();
        }
    }

    static final int teen_pro_YT_REFRESH = 100;
    static final int teen_pro_YT_STEP = 10;
    static final int teen_pro_YT_CHESTS = 16;
    static final int teen_pro_YT_DEPOT_CHESTS = 64;
    static final int teen_pro_YT_PATIENCE = 300;
    static final int teen_pro_YT_GIVE_UP = 900;
    static final double teen_pro_YT_FAR = 7.0D;
    static final double teen_pro_YT_RESUME = 3.0D;
    static final int teen_pro_YT_IDLE_LIMIT = 280;
    static final int teen_pro_YT_BREAK = 720;
    static final int teen_pro_YT_SPEAK_EVERY = 1_200;
    static final int teen_pro_YT_FAILURE_PAUSE = 400;
    static final int teen_pro_YT_AVOIDED = 32;
    static final int teen_pro_YT_TENDED = 64;
    static final int teen_pro_YT_RING_EVERY = 1_200;
    static final int teen_pro_YT_PLOT_MARGIN = 1;
    static final int[][] teen_pro_YT_AROUND = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    static final int[] teen_pro_YT_LEVELS = {0, -1, 1, -2, -3};
    private static final Logger teen_pro_YT_LOGGER = LogUtils.getLogger();

    private final MinecraftLifeService teen_pro_YT_service;
    private final MinecraftServer teen_pro_YT_server;
    private final RandomGenerator teen_pro_YT_random;
    private final Map<UUID, Post> teen_pro_YT_posts = new HashMap<>();
    private final Map<UUID, Shift> teen_pro_YT_shifts = new HashMap<>();
    private final Map<UUID, List<Post>> teen_pro_YT_depots = new HashMap<>();
    private final Map<ServerLevel, List<ColonySites.Box>> teen_pro_YT_plots = new IdentityHashMap<>();
    private final Set<ColonyBlockKind> teen_pro_YT_failed = EnumSet.noneOf(ColonyBlockKind.class);
    private boolean teen_pro_YT_dirty = true;
    private long teen_pro_YT_tick;

    ColonyJobs(MinecraftLifeService service, MinecraftServer server, RandomGenerator random) {
        teen_pro_YT_service = service;
        teen_pro_YT_server = server;
        teen_pro_YT_random = random;
    }

    private final SupplyNetwork supply=new SupplyNetwork(this);
    SupplyNetwork supply() {return supply;}
    Map<UUID,Post> posts() {return teen_pro_YT_posts;}
    List<Post> depots(UUID colony) {return teen_pro_YT_depots.getOrDefault(colony,List.of());}

    void resumeAfterDelivery(UUID lifeId) {
        var shift=teen_pro_YT_shifts.get(lifeId);
        if (shift!=null) {
            shift.teen_pro_YT_rest=0;
            shift.busy();
        }
    }

    void wake(UUID colony,String item) {
        for (var e:teen_pro_YT_posts.entrySet()) {
            var post=e.getValue();
            if (!colony.equals(post.colony())) continue;
            var shift=teen_pro_YT_shifts.get(e.getKey());
            if (shift==null || shift.rest()<=teen_pro_YT_tick) continue;
            var shop=colonyloom.core.life.work.CraftBook.workshop(post.kind().id());
            if (shop!=null && shop.products().stream().anyMatch(id->id.equals(item)
                    || WorkItems.tag(item) && WorkItems.matches(item,WorkItems.sample(id)))) {
                shift.teen_pro_YT_rest=0;
                shift.busy();
            }
        }
    }

    void tick(long tick) {
        teen_pro_YT_tick = tick;
        if (teen_pro_YT_dirty || tick % teen_pro_YT_REFRESH == 0) refresh();
        if (tick % teen_pro_YT_STEP != 0 || teen_pro_YT_posts.isEmpty()) return;
        for (Map.Entry<UUID, Post> entry : teen_pro_YT_posts.entrySet()) step(entry.getKey(), entry.getValue());
    }

    public void changed() { teen_pro_YT_dirty = true; }

    Job job(UUID lifeId) {
        Post post = teen_pro_YT_posts.get(lifeId);
        if (post == null || post.job() == null) return null;
        Shift shift = teen_pro_YT_shifts.get(lifeId);
        return shift != null && teen_pro_YT_tick < shift.rest() ? null : post.job();
    }

    BlockPos spot(UUID lifeId) {
        Shift shift = teen_pro_YT_shifts.get(lifeId);
        return shift == null ? null : shift.spot();
    }

    boolean resume(UUID lifeId, Entity body, String activityId) {
        Post post = teen_pro_YT_posts.get(lifeId);
        Shift shift = teen_pro_YT_shifts.get(lifeId);
        if (post==null || post.job()==null || !post.job().activityId().equals(activityId) || body.level()!=post.level()) return false;
        if (body instanceof CitizenEntity guard && WorkRole.of(post.kind())==WorkRole.teen_pro_YT_POST
                && post.level().isLoaded(post.pos()) && post.level().getBlockEntity(post.pos()) instanceof ColonyBlockEntity hut
                && WorkRole.WorkPost.patrol(post.kind(),guard,hut.tier())) {
            var area=teen_pro_YT_service.territory(post.colony());
            if (area!=null && area.contains(new WorldPosition(area.dimension(),body.getBlockX(),body.getBlockY(),body.getBlockZ()))) return true;
        }
        if (shift==null) return false;
        BlockPos spot = shift.spot();
        return spot != null && body.level() == post.level() && spot.distToCenterSqr(body.getX(), body.getY(), body.getZ()) <= teen_pro_YT_RESUME * teen_pro_YT_RESUME
                && body instanceof net.minecraft.world.entity.Mob mob && ResidentRoute.clear(mob,spot,mob.getEyePosition());
    }

    Post assigned(UUID id) {return teen_pro_YT_posts.get(id);}

    public BlockPos workplace(UUID lifeId) {
        Post post = teen_pro_YT_posts.get(lifeId);
        return post == null ? null : post.pos();
    }

    public String status(UUID lifeId) {
        Shift shift = teen_pro_YT_shifts.get(lifeId);
        return teen_pro_YT_posts.containsKey(lifeId) && shift != null ? shift.status() : "";
    }

    public boolean resting(UUID lifeId) {
        Shift shift = teen_pro_YT_shifts.get(lifeId);
        return shift != null && teen_pro_YT_tick < shift.rest();
    }

    boolean claimed(ServerLevel level, BlockPos pos) {
        for (ColonySites.Box box : teen_pro_YT_plots.getOrDefault(level, List.of()))
            if (pos.getX() >= box.minX() && pos.getX() <= box.maxX() && pos.getZ() >= box.minZ() && pos.getZ() <= box.maxZ()) return true;
        return false;
    }

    private void refresh() {
        teen_pro_YT_dirty = false;
        // Old saves only pinned some professions. Reconnect one living worker per post.
        var claimed=new java.util.HashSet<UUID>();
        var vacancies=new ArrayList<ColonyBlockEntity>();
        for (var level:teen_pro_YT_server.getAllLevels()) for (var building:ColonyBlocks.loaded(level)) {
            var type=ColonySites.kind(building.getBlockState());
            if (building.colony()==null || type==null || type.profession()==null) continue;
            for (var id:building.staff()) {
                var c=teen_pro_YT_service.registry().findCitizen(id).orElse(null);
                if (c==null || c.lifecycle()!=CitizenRecord.Lifecycle.ALIVE || !c.colonyId().equals(building.colony())
                        || !type.profession().equals(c.professionId()) || !claimed.add(id)) building.assign(id,false);
            }
            if (building.staff().isEmpty() && building.stage()==ColonyBlockEntity.teen_pro_YT_DONE) vacancies.add(building);
        }
        vacancies.sort(Comparator.comparingLong(b->b.getBlockPos().asLong()));
        var available=new HashMap<UUID,Map<String,ArrayDeque<UUID>>>();
        for (var building:vacancies) {
            var roles=available.computeIfAbsent(building.colony(),colony->{
                var map=new HashMap<String,ArrayDeque<UUID>>();
                for (var c:teen_pro_YT_service.registry().citizens(colony)) {
                    if (c.professionId()==null || claimed.contains(c.citizenId()) || c.lifecycle()!=CitizenRecord.Lifecycle.ALIVE) continue;
                    var state=teen_pro_YT_service.life().byBody(c.citizenId());
                    if (state!=null && (state.deceased() || state.child())) continue;
                    map.computeIfAbsent(c.professionId(),ignored->new ArrayDeque<>()).add(c.citizenId());
                }
                return map;
            });
            var candidates=roles.get(ColonySites.kind(building.getBlockState()).profession());
            if (candidates!=null && !candidates.isEmpty()) building.assign(candidates.removeFirst(),true);
        }
        teen_pro_YT_depots.clear();
        teen_pro_YT_plots.clear();
        Map<UUID, Map<String, List<Post>>> open = new HashMap<>();
        for (ServerLevel level : teen_pro_YT_server.getAllLevels()) {
            List<ColonySites.Box> plots = new ArrayList<>();
            for (ColonyBlockEntity entity : ColonyBlocks.loaded(level)) {
                BlockState state = entity.getBlockState();
                ColonyBlockKind kind = ColonySites.kind(state);
                if (kind == null) continue;
                Direction facing = state.getValue(ColonyBlock.teen_pro_YT_FACING);
                int turns = ColonySites.turns(facing);
                BlockPos pos = entity.getBlockPos().immutable();
                plots.add(ColonySites.box(entity.origin(), turns, kind.plan(), teen_pro_YT_PLOT_MARGIN));
                UUID colony = entity.colony();
                WorkRole role = WorkRole.of(kind);
                boolean depot = kind.storage(), staffed = role != null && kind.profession() != null && entity.stage() == ColonyBlockEntity.teen_pro_YT_DONE;
                if (colony == null || !depot && !staffed) continue;
                List<BlockPos> chests = new ArrayList<>();
                ColonySites.storages(level, entity.origin(), state, chests, depot ? teen_pro_YT_DEPOT_CHESTS : teen_pro_YT_CHESTS);
                chests.sort(Comparator.comparingLong(BlockPos::asLong));
                BlockPos door = ColonySites.stand(level, entity.origin(), facing).immutable();
                Job job = role == null ? null : new Job(role.activity(), new WorldPosition(level.dimension().location().toString(), door.getX(), door.getY(), door.getZ()));
                Post post = new Post(level, pos, kind, turns, colony, job, door, List.copyOf(chests));
                if (depot) {
                    if (!chests.isEmpty()) teen_pro_YT_depots.computeIfAbsent(colony, ignored -> new ArrayList<>()).add(post);
                }
                if (staffed) {
                    open.computeIfAbsent(colony, ignored -> new HashMap<>()).computeIfAbsent(kind.profession(), ignored -> new ArrayList<>()).add(post);
                }
            }
            if (!plots.isEmpty()) teen_pro_YT_plots.put(level, plots);
        }
        Map<UUID, Post> assigned = new HashMap<>();
        if (!open.isEmpty()) {
            Map<UUID,Post> pins=new HashMap<>();
            for (Map<String, List<Post>> byProfession : open.values())
                for (List<Post> posts : byProfession.values()) {
                    posts.sort(Comparator.comparingLong(post -> post.pos().asLong()));
                    for (var post:posts) if (post.level().getBlockEntity(post.pos()) instanceof ColonyBlockEntity building)
                        for (var body:building.staff()) pins.putIfAbsent(body,post);
                }
            List<LifeState> states = new ArrayList<>(teen_pro_YT_service.life().states());
            states.sort(Comparator.comparing(LifeState::citizenId));
            for (LifeState state : states) {
                if (state.deceased() || state.child()) continue;
                Map<String, List<Post>> byProfession = open.get(state.colonyId());
                if (byProfession == null) continue;
                CitizenRecord citizen = teen_pro_YT_service.registry().findCitizen(state.body()).orElse(null);
                if (citizen == null || citizen.lifecycle() != CitizenRecord.Lifecycle.ALIVE || citizen.professionId() == null) continue;
                List<Post> posts = byProfession.get(citizen.professionId());
                if (posts == null) continue;
                Post pin=pins.get(citizen.citizenId());
                if (pin!=null && posts.contains(pin)) assigned.put(state.citizenId(),pin);
            }
        }
        teen_pro_YT_shifts.entrySet().removeIf(entry -> {
            Post now = assigned.get(entry.getKey()), before = teen_pro_YT_posts.get(entry.getKey());
            return now == null || before == null || now.level() != before.level() || !now.pos().equals(before.pos());
        });
        teen_pro_YT_posts.clear();
        teen_pro_YT_posts.putAll(assigned);
    }

    private void step(UUID lifeId, Post post) {
        Entity unit = teen_pro_YT_service.entity(lifeId);
        if (unit != null && teen_pro_YT_service.campaign().deployed(unit.getUUID())) return;
        LifeState state = teen_pro_YT_service.life().state(lifeId);
        WorkRole role = WorkRole.of(post.kind());
        Shift shift = teen_pro_YT_shifts.get(lifeId);
        Activity activity = state == null ? null : state.activity();
        if (role == null || activity == null || !role.activity().equals(activity.activityId())) {
            if (shift != null) shift.away();
            return;
        }
        if (!activity.performing()) return;
        if (shift == null) {
            shift = new Shift();
            teen_pro_YT_shifts.put(lifeId, shift);
        }
        if (teen_pro_YT_tick < shift.next() || teen_pro_YT_tick < shift.rest()) return;
        if (!(teen_pro_YT_service.entity(lifeId) instanceof CitizenEntity body) || body.level() != post.level()) return;
        if (!post.level().isLoaded(post.pos()) || !(post.level().getBlockEntity(post.pos()) instanceof ColonyBlockEntity hut)
                || hut.stage() != ColonyBlockEntity.teen_pro_YT_DONE || ColonySites.kind(hut.getBlockState()) != post.kind()) {
            teen_pro_YT_dirty = true;
            return;
        }
        try {
            var current=new WorkContext(this, teen_pro_YT_service, post, hut, state, body, shift, teen_pro_YT_tick, teen_pro_YT_random);
            if (body.survival().active() || teen_pro_YT_service.campaign().deployed(body.getUUID())) return;
            if (teen_pro_YT_tick >= shift.nextGear) {
                shift.nextGear=teen_pro_YT_tick+200;
                if (post.kind()!=ColonyBlockKind.COURIER_HUT && !supply.carrying(current)) {
                    var nearby=post.door().distToCenterSqr(body.position())<=16;
                    WorkerGear.armor(body,nearby?current.stock():List.of(),hut.tier());
                }
            }
            if (!supply.dispatch(current)) role.act(current);
            body.inventory().setChanged();
            long wait = shift.next() - teen_pro_YT_tick;
            if (wait > 4) shift.next(teen_pro_YT_tick + Math.max(1,wait * (100-8*current.research(0)) / (10*(9+hut.tier()))));
        } catch (RuntimeException failure) {
            shift.reset();
            shift.status("");
            shift.next(teen_pro_YT_tick + teen_pro_YT_FAILURE_PAUSE);
            if (teen_pro_YT_failed.add(post.kind())) teen_pro_YT_LOGGER.error("Colonyloom work at the {} failed; its workers pause and try again", post.kind().id(), failure);
        }
    }

    List<Store> stores(ServerLevel level, List<BlockPos> positions) {
        List<Store> stores = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            if (!level.isLoaded(pos)) continue;
            BlockEntity entity = level.getBlockEntity(pos);
            if ((entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity) && entity instanceof Container container) stores.add(Store.of(container));
        }
        return stores;
    }

    List<Store> depot(Post post) {
        List<Post> depots = teen_pro_YT_depots.get(post.colony());
        if (depots == null) return List.of();
        var nearest=depotDoor(post);
        if (nearest==null) return List.of();
        for (var depot:depots) if (depot.level()==post.level() && depot.door().equals(nearest))
            return stores(post.level(),depot.chests().stream().filter(p->!post.chests().contains(p)).toList());
        return List.of();
    }

    List<Store> depot(ServerLevel level,UUID colony,List<BlockPos> local) {
        var unique=new java.util.LinkedHashSet<BlockPos>();
        for (Post depot:teen_pro_YT_depots.getOrDefault(colony,List.of())) {
            if (depot.level()==level) unique.addAll(depot.chests());
        }
        unique.removeAll(local);
        return stores(level,List.copyOf(unique));
    }

    BlockPos depotDoor(Post post) {
        List<Post> depots = teen_pro_YT_depots.get(post.colony());
        if (depots == null) return null;
        BlockPos best = null;
        double nearest = Double.MAX_VALUE;
        for (Post depot : depots) {
            if (depot.level() != post.level() || depot.pos().equals(post.pos())) continue;
            double distance = depot.door().distSqr(post.door());
            if (distance < nearest) {
                nearest = distance;
                best = depot.door();
            }
        }
        return best;
    }

    static boolean walkable(ServerLevel level, BlockPos feet) {
        if (!level.isLoaded(feet)) return false;
        BlockState at = level.getBlockState(feet), below = level.getBlockState(feet.below());
        if (!at.getCollisionShape(level, feet).isEmpty() || !at.getFluidState().isEmpty()) return false;
        if (!level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) return false;
        return below.isFaceSturdy(level, feet.below(), Direction.UP) || below.is(Blocks.FARMLAND) || below.is(Blocks.DIRT_PATH);
    }

    static BlockPos footing(ServerLevel level, BlockPos target) {
        for (int dy : teen_pro_YT_LEVELS) {
            for (int[] offset : teen_pro_YT_AROUND) {
                BlockPos feet = target.offset(offset[0], dy, offset[1]);
                if (walkable(level, feet)) return feet;
            }
        }
        return null;
    }
}
