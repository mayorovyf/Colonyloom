package colonyloom.minecraft.life;

import colonyloom.core.citizen.CitizenRecord;
import colonyloom.core.config.SimulationLimits.Resource;
import colonyloom.core.colony.*;
import colonyloom.core.life.RichText;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.minecraft.life.block.*;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.ColonyStock.Need;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import static colonyloom.minecraft.life.block.ColonyBlockKind.*;

final class Frontier {
    static final UUID INDEPENDENT = UUID.fromString("baee9df2-45ab-40a0-ad6a-10261b079f73");
    static final List<ColonyBlockKind> KIT = List.of(FARMER,
            GUARD_TOWER, LUMBERJACK, RESIDENCE, BARRACKS, UNIVERSITY, RESIDENCE, BAKER, ARCHERY, GATEHOUSE, COMBAT_ACADEMY, SCHOOL, LIBRARY, LABORATORY, INSTITUTE);
    private final Deque<BlockPos> candidates = new ArrayDeque<>();

    private final Deque<BlockPos> abandoned=new ArrayDeque<>();
    void offerRuin(long seed,int x,int z) {
        if (abandoned.size()<128 && Ruins.candidate(seed,x,z)) abandoned.addLast(new BlockPos(x,0,z));
    }
    void offer(int x, int z) {
        if (candidates.size() < 128) candidates.addLast(new BlockPos(x, 0, z));
    }

    private static BlockPos surface(ServerLevel level, int x, int z) {
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    private static boolean neighboursReady(ServerLevel level,BlockPos center) {
        for (int dx=-16;dx<=16;dx+=16) for (int dz=-16;dz<=16;dz+=16)
            if (!level.isLoaded(center.offset(dx,0,dz))) return false;
        return true;
    }

    private void settle(MinecraftLifeService service, ServerLevel level) {
        BlockPos at = candidates.pollFirst();
        if (at == null || !service.sites().settings().mayor()) return;
        if (!level.isLoaded(at)) return;
        if (!level.isPositionEntityTicking(at)) {
            candidates.addLast(at);
            return;
        }
        int x = at.getX(), z = at.getZ();
        BlockPos center = surface(level, x, z);
        if (!level.getWorldBorder().isWithinBounds(center.offset(-48,0,-48))
                || !level.getWorldBorder().isWithinBounds(center.offset(47,0,47))
                || center.distSqr(level.getSharedSpawnPos()) < 192*192) return;
        Territory area = new Territory(level.dimension().location().toString(), x-48,z-48,x+47,z+47);
        if (Ruins.of(level).intersects(area)) return;
        int villages = 0;
        for (ColonyRuntime colony : service.registry().colonies()) {
            if (area.overlaps(colony.territory())) return;
            if (Campaign.npc(service,colony)) villages++;
        }
        var limits = service.registry().admission().limits();
        int cap = Math.min(24, limits.resource(Resource.COLONIES));
        if (villages >= cap-1 || service.registry().colonies().size() >= cap
                || service.registry().citizens().size()+5 > limits.resource(Resource.CITIZENS)) return;
        if (!neighboursReady(level,center)) {
            candidates.addLast(at);
            return;
        }
        if (!level.getChunkAt(center).getBlockEntities().isEmpty()) return;
        var village=new VillageStart(level,center);
        if (!village.prepare()) return;
        List<BlockPos> spots=VillageLayout.ARRIVALS.stream().map(dx->center.offset(dx,0,0)).toList();
        if (spots.stream().anyMatch(p -> !level.isPositionEntityTicking(p))) return;
        UUID id=UUID.randomUUID();
        ColonyRuntime colony=new ColonyRuntime(id,"Слобода " + (villages+1),area,id,Map.of(),1,1,false,null,false);
        if (!village.install(service,colony)) return;
        for (BlockPos spot : spots) {
            UUID citizen = LifeCitizens.create(service.server(),level,id,spot).citizenId();
            if (citizen != null && spot.equals(spots.getFirst()))
                LifeCitizens.run(service.server(), service.server().createCommandSourceStack(),
                        "colonyloom citizen assign " + citizen + " " + GUARD_TOWER.profession());
        }
    }

    static void equip(net.minecraft.world.SimpleContainer container) {
        var stock = List.of(Store.of(container));
        Map<Item,Integer> counts = new LinkedHashMap<>();
        for (var kind : KIT) {
            counts.merge(ColonyBlocks.block(kind).asItem(),1,Integer::sum);
            for (var cell : kind.plan().cells()) if (cell.material() != BuildMaterial.CLEAR)
                counts.merge(ColonyMaterials.free(cell.material()),1,Integer::sum);
        }
        counts.put(Items.BREAD,128);
        counts.put(Items.BOOK,6);
        counts.put(Items.IRON_INGOT,16);
        counts.put(Items.PAPER,32);
        counts.put(Items.LAPIS_LAZULI,16);
        counts.put(Items.GOLD_INGOT,8);
        counts.put(Items.AMETHYST_SHARD,8);
        counts.merge(Items.OAK_LOG,24,Integer::sum);
        counts.merge(Items.COBBLESTONE,16,Integer::sum);
        counts.put(Items.WHEAT_SEEDS,64);
        counts.put(Items.IRON_HOE,1);
        counts.put(Items.IRON_AXE,1);
        counts.forEach((item,n) -> {
            if (!ColonyStock.put(stock,new ItemStack(item,n)).isEmpty()) throw new IllegalStateException("Settlement supplies exceed caravan capacity");
        });
    }

    static List<Store> stores(MinecraftLifeService service, ServerLevel level, UUID id) {
        return service.sites().containers(level,id).stream().distinct().map(Store::of).toList();
    }

    static String upgrade(MinecraftLifeService service, ServerLevel level, ColonyBlockEntity hut) {
        ColonyRuntime colony = service.colony(hut.colony());
        if (colony == null || !colony.available() || hut.stage()!=ColonyBlockEntity.teen_pro_YT_DONE || hut.tier()>=5)
            return RichText.key("screen.colonyloom.site.already");
        int knowledge = ColonyBlocks.loaded(level).stream().filter(h -> colony.colonyId().equals(h.colony())
                && ColonySites.kind(h.getBlockState())==TOWN_HALL).mapToInt(ColonyBlockEntity::knowledge).max().orElse(0);
        int cost = FrontierRules.upgradeCost(hut.tier(),knowledge);
        if (cost < 0) return RichText.key("frontier.locked");
        cost=Math.max(1,cost-Science.rank(level,hut.colony(),Science.HOMES,4));
        if (!ColonyStock.take(stores(service,level,hut.colony()),List.of(Need.of(Items.IRON_INGOT,cost))))
            return RichText.key("frontier.iron");
        hut.improve();
        return RichText.key("frontier.success");
    }

    void tick(MinecraftLifeService service) {
        ServerLevel overworld=service.server().overworld();
        BlockPos old=abandoned.pollFirst();
        if (old!=null && overworld.isLoaded(old)) {
            if (overworld.isPositionEntityTicking(old)) Ruins.generate(service,overworld,old);
            else abandoned.addLast(old);
        }
        settle(service,overworld);
        for (ServerLevel level : service.server().getAllLevels()) {
            Map<UUID,List<ColonyBlockEntity>> groups = new HashMap<>();
            for (var hut : ColonyBlocks.loaded(level)) if (hut.colony()!=null)
                groups.computeIfAbsent(hut.colony(),k -> new ArrayList<>()).add(hut);
            for (var entry : groups.entrySet()) {
                var colony = service.colony(entry.getKey());
                if (colony==null || !colony.available()) continue;
                var huts = entry.getValue();
                var hall = huts.stream().filter(h -> ColonySites.kind(h.getBlockState())==TOWN_HALL)
                        .min(Comparator.comparingLong(h -> h.getBlockPos().asLong())).orElse(null);
                if (hall==null || !level.isPositionEntityTicking(hall.getBlockPos())) continue;
                boolean waiting = Pioneers.tick(service,level,colony,hall);
                Map<String,LivingEntity> workers = new HashMap<>();
                List<LivingEntity> people = new ArrayList<>();
                int count=0;
                for (CitizenRecord citizen : service.registry().citizens(colony.colonyId())) {
                    if (citizen.lifecycle()!=CitizenRecord.Lifecycle.ALIVE) continue;
                    count++;
                    LifeState state = service.life().byBody(citizen.citizenId());
                    if (state==null || state.deceased() || state.child()) continue;
                    if (hall.mayor()==null && Campaign.npc(service,colony)) hall.mayor(state.citizenId());
                    if (!(service.entity(state.citizenId()) instanceof LivingEntity body) || !body.isAlive() || body.level()!=level) continue;
                    people.add(body);
                    if (citizen.professionId()!=null) workers.putIfAbsent(citizen.professionId(),body);
                }
                if (people.isEmpty()) continue;
                long now = level.getGameTime();
                boolean manage = hall.mayor()!=null && service.sites().settings().mayor();
                var science=Science.of(level);
                science.tick(service,level,colony.colonyId(),huts,workers,people);
                var book=science.book(colony.colonyId());
                int discoveries=book.complete.cardinality();
                int legacy=discoveries>=20?3:discoveries>=10?2:discoveries>=3?1:0;
                if (hall.knowledge()<legacy) hall.discover(now);
                int beds=0;
                Set<LivingEntity> guarding = new HashSet<>();
                for (var hut : huts) {
                    if (hut.stage()!=ColonyBlockEntity.teen_pro_YT_DONE) continue;
                    var kind = ColonySites.kind(hut.getBlockState());
                    if (kind==null) continue;
                    if (kind==RESIDENCE) beds+=FrontierRules.capacity(hut.tier(),hall.knowledge())+book.rank(Science.HOMES,0);
                    var worker=workers.get(kind.profession());
                    if (worker==null || !level.isPositionEntityTicking(worker.blockPosition())) continue;
                    if (!service.campaign().deployed(worker.getUUID()) && (kind==GUARD_TOWER || kind==BARRACKS || kind==BARRACKS_TOWER) && guarding.add(worker))
                        protect(level,worker,hut.tier(),hall.knowledge(),book);
                    if (manage && now%200<20 && (kind==FARMER || kind==LUMBERJACK)) supply(service,level,hut,kind);
                }
                if (!waiting && manage && count<beds && now>=hall.arrival() && now%200<20) recruit(service,level,hall,count,beds);

            }
        }
    }

    private static void supply(MinecraftLifeService service, ServerLevel level, ColonyBlockEntity hut, ColonyBlockKind kind) {
        List<BlockPos> chests = new ArrayList<>();
        ColonySites.storages(level,hut.origin(),hut.getBlockState(),chests,4);
        var dest = service.jobs().stores(level,chests);
        if (dest.isEmpty()) return;
        var source = stores(service,level,hut.colony()).stream().filter(s -> dest.stream().noneMatch(t -> t.container()==s.container())).toList();
        var tools = kind==FARMER ? net.minecraft.tags.ItemTags.HOES : net.minecraft.tags.ItemTags.AXES;
        if (ColonyStock.count(dest,s -> s.is(tools))==0) ColonyStock.move(source,dest,s -> s.is(tools),1);
        if (kind==FARMER && ColonyStock.count(dest,WorkFarm::seed)<4) ColonyStock.move(source,dest,WorkFarm::seed,16);
    }

    private static void recruit(MinecraftLifeService service, ServerLevel level, ColonyBlockEntity hall, int count, int beds) {
        var stock = stores(service,level,hall.colony());
        var book=Science.of(level).book(hall.colony());
        int discount=book.rank(Science.HOMES,2);
        if (!FrontierRules.canInvite(count,beds,level.getGameTime(),hall.arrival(),discount+ColonyStock.count(stock,s -> s.is(Items.BREAD)))) return;
        var spots=ColonyFounding.spots(level,hall.getBlockPos(),12+4*book.rank(Science.HOMES,3));
        for (var pos:spots) {
            var box = new AABB(pos).expandTowards(0,1,0);
            if (!level.noCollision(box) || !level.getEntitiesOfClass(LivingEntity.class,box).isEmpty()) continue;
            if (LifeCitizens.create(service.server(),level,hall.colony(),pos).citizenId()!=null) {
                ColonyStock.take(stock,List.of(Need.of(Items.BREAD,8-discount)));
                hall.arrived(level.getGameTime()+240*(100-8*book.rank(Science.HOMES,1))/hall.tier());
            }
            return;
        }
    }

    private static void protect(ServerLevel level, LivingEntity guard, int tier, int knowledge, Science.Book book) {
        var threat = level.getEntitiesOfClass(Monster.class, guard.getBoundingBox().inflate(10+tier*2+book.rank(Science.BOW,3),6,10+tier*2+book.rank(Science.BOW,3)),
                m -> m.isAlive() && guard.hasLineOfSight(m) && (m instanceof Zombie || m instanceof AbstractSkeleton
                        || m instanceof Spider || m instanceof Creeper || m instanceof AbstractIllager))
                .stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(guard))).orElse(null);
        if (threat==null) return;
        var arrow = new net.minecraft.world.entity.projectile.Arrow(level,guard,new ItemStack(Items.ARROW),null);
        double x = threat.getX()-guard.getX(), z = threat.getZ()-guard.getZ();
        arrow.shoot(x,threat.getY(0.5)-arrow.getY()+Math.sqrt(x*x+z*z)*0.12,z,1.8f,3);
        arrow.setBaseDamage(1.5+tier*0.4+book.rank(Science.BOW,4)*0.2+(knowledge>=2?1:0));
        arrow.pickup=net.minecraft.world.entity.projectile.AbstractArrow.Pickup.DISALLOWED;
        level.addFreshEntity(arrow);
    }
}
