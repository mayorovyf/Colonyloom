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


    private final Deque<BlockPos> abandoned=new ArrayDeque<>();
    void offerRuin(long seed,int x,int z) {
        if (abandoned.size()<128 && Ruins.candidate(seed,x,z)) abandoned.addLast(new BlockPos(x,0,z));
    }
    private static BlockPos surface(ServerLevel level, int x, int z) {
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    // The street and all four buildings are contained in this rectangle.
    private static boolean neighboursReady(ServerLevel level,BlockPos center) {
        int x=center.getX(),z=center.getZ();
        for (int i=(x-15)>>4;i<=(x+15)>>4;i++) for (int j=(z-14)>>4;j<=(z+14)>>4;j++)
            if (level.getChunkSource().getChunkNow(i,j)==null) return false;
        return true;
    }

    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();

    // Only during initial world creation. Each selected corner touches four full chunks.
    void bootstrap(MinecraftLifeService service,ServerLevel level) {
        long started=System.nanoTime();
        int loaded=0,water=0,steep=0;
        var spawn=level.getSharedSpawnPos();
        search: for (int radius:VillageSurvey.RADII) {
            var ring=VillageSurvey.rank(level,radius);
            water+=ring.water(); steep+=ring.steep();
            int tried=0;
            for (var site:ring.dry()) {
                if (tried>=2) break;
                if (loaded>=VillageSurvey.MAX_SITES) break search;
                tried++;loaded++;
                var at=site.pos();
                int x=at.getX()>>4,z=at.getZ()>>4;
                for (int i=x-1;i<=x;i++) for (int j=z-1;j<=z;j++) level.getChunk(i,j);
                for (int dx:new int[]{0,-1}) for (int dz:new int[]{0,-2,1}) {
                    BlockPos p=at.offset(dx,0,dz);
                    if (!neighboursReady(level,p)) continue;
                    if (settle(service,level,p,true)==VillageQueue.Result.DONE) {
                        if (service.registry().colonies().isEmpty()) {
                            LOG.warn("No free colony or citizen capacity for a starter village");
                            return;
                        }
                        LOG.info("Starter village x={} z={} distance={} radius={} loaded={} water={} steep={} elapsedMs={}",
                            p.getX(),p.getZ(),Math.round(Math.hypot(p.getX()-spawn.getX(),p.getZ()-spawn.getZ())),
                            radius,loaded,water,steep,(System.nanoTime()-started)/1000000L);
                        return;
                    }
                }
                VillageQueue.of(level).offer(at);
            }
        }
        LOG.warn("Starter village search exhausted loaded={} water={} steep={} elapsedMs={}. New terrain search remains active",
                loaded,water,steep,(System.nanoTime()-started)/1000000L);
    }

    static boolean inside(ServerLevel level,BlockPos at) {
        return level.getWorldBorder().isWithinBounds(at.offset(-48,0,-48))
                && level.getWorldBorder().isWithinBounds(at.offset(47,0,47));
    }

    private VillageQueue.Result settle(MinecraftLifeService service, ServerLevel level,BlockPos at,boolean first) {
        int x=at.getX(),z=at.getZ();
        var spawn=level.getSharedSpawnPos();
        int buffer=first || service.registry().colonies().isEmpty()?116:192;
        if (!inside(level,at) || Math.max(Math.abs(x-spawn.getX()),Math.abs(z-spawn.getZ()))<buffer)
            return VillageQueue.Result.NEXT;
        Territory area = new Territory(level.dimension().location().toString(), x-48,z-48,x+47,z+47);
        if (Ruins.of(level).intersects(area)) return VillageQueue.Result.NEXT;
        int villages = 0;
        for (ColonyRuntime colony : service.registry().colonies()) {
            if (area.overlaps(colony.territory())) return VillageQueue.Result.NEXT;
            if (Campaign.npc(service,colony)) villages++;
        }
        var limits = service.registry().admission().limits();
        int cap = limits.resource(Resource.COLONIES);
        if (villages >= cap-1 || service.registry().colonies().size() >= cap
                || service.registry().citizens().size()+5 > limits.resource(Resource.CITIZENS)) return VillageQueue.Result.DONE;

        boolean virgin=first || VillageQueue.of(level).untouched(level,at);
        int[] heights=new int[9];
        int n=0;
        for (int dx=-10;dx<=10;dx+=10) for (int dz=-9;dz<=9;dz+=9) {
            var sample=virgin?level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,new BlockPos(x+dx,0,z+dz)):surface(level,x+dx,z+dz);
            int adjustment=VillageStart.ground(0,virgin,i->level.getBlockState(sample.above(i)));
            heights[n++]=sample.getY()+(adjustment==Integer.MIN_VALUE?0:adjustment);
        }
        Arrays.sort(heights);
        BlockPos center=new BlockPos(x,heights[4],z);
        var village=new VillageStart(level,center,virgin);
        if (!village.prepare()) {
            LOG.debug("Terrain mismatch at {} virgin={}",center,virgin);
            return VillageQueue.Result.NEXT;
        }
        UUID id=UUID.randomUUID();
        ColonyRuntime colony=new ColonyRuntime(id,VillageStyle.name(level.getSeed(),center,villages),area,id,Map.of(),1,1,false,null,false);
        int extra=village.prepareHomes(first);
        if (extra<2 || !village.install(service,colony)) return VillageQueue.Result.NEXT;
        var realms=Realms.of(level);
        realms.state(id).putLong("villageStreet",center.asLong());
        realms.setDirty();
        LOG.info("Settlement layout x={} z={} style={} residences={} buildings={}",x,z,VillageStyle.at(level.getSeed(),center),1+extra,4+extra);
        return VillageQueue.Result.DONE;
    }

    // Buildings can be installed before entities tick. Never forget a failed arrival.
    private boolean arrive(MinecraftLifeService service,ServerLevel level,UUID id) {
        var realms=Realms.of(level);
        var data=realms.state(id);
        if (!data.contains("villageStreet")) return false;
        BlockPos center=BlockPos.of(data.getLong("villageStreet"));
        int arrived=Math.max(data.getInt("villageSettlers"),service.registry().citizens(id).size());
        for (int dx:VillageLayout.ARRIVALS) {
            if (arrived>=VillageLayout.ARRIVALS.size()) break;
            BlockPos spot=center.offset(dx,0,0);
            if (!level.isPositionEntityTicking(spot) || !ColonyFounding.standable(level,spot)
                    || !level.getEntities(null,new AABB(spot).expandTowards(0,1,0)).isEmpty()) continue;
            UUID citizen=LifeCitizens.create(service.server(),level,id,spot).citizenId();
            if (citizen==null) break;
            data.putInt("villageSettlers",++arrived);
            realms.setDirty();
            if (arrived==1) LifeCitizens.run(service.server(), service.server().createCommandSourceStack(),
                    "colonyloom citizen assign " + citizen + " " + GUARD_TOWER.profession());
        }
        if (arrived>=VillageLayout.ARRIVALS.size()) {
            data.remove("villageStreet");
            data.remove("villageSettlers");
            realms.setDirty();
        }
        return true;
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
        counts.put(Items.STONE_AXE,2);
        counts.put(Items.STONE_PICKAXE,2);
        counts.put(Items.STONE_SHOVEL,2);
        counts.put(Items.WOODEN_AXE,2);
        counts.put(Items.WOODEN_HOE,2);
        counts.put(Items.WOODEN_PICKAXE,2);
        counts.put(Items.WOODEN_SHOVEL,2);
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
        if (service.sites().conflict(level,hut)!=null || !service.sites().order(level,hut))
            return RichText.key("screen.colonyloom.site.already");
        hut.upgradeIron(cost);
        return RichText.key("screen.colonyloom.site.ordered");
    }

    void generate(MinecraftLifeService service) {
        var world=service.server().overworld();
        VillageQueue.of(world).process(at -> world.isLoaded(at) && neighboursReady(world,at),
                at -> settle(service,world,at,false));
    }

    void tick(MinecraftLifeService service) {
        ServerLevel overworld=service.server().overworld();
        BlockPos old=abandoned.pollFirst();
        if (old!=null && overworld.isLoaded(old)) {
            if (overworld.isPositionEntityTicking(old)) Ruins.generate(service,overworld,old);
            else abandoned.addLast(old);
        }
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
                boolean waiting = arrive(service,level,entry.getKey()) || Pioneers.tick(service,level,colony,hall);
                var posts=new HashMap<BlockPos,ColonyBlockEntity>();
                var staffed=new HashSet<BlockPos>();
                for (var h:huts) if (h.stage()==ColonyBlockEntity.teen_pro_YT_DONE) posts.put(h.getBlockPos(),h);
                boolean doctor=false;
                var science=Science.of(level);
                var book=science.book(colony.colonyId());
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
                    if (citizen.professionId()==null || service.campaign().deployed(body.getUUID()) ||
                            !level.isPositionEntityTicking(body.blockPosition())) continue;
                    if (INFIRMARY.profession().equals(citizen.professionId())) doctor=true;
                    var post=posts.get(service.jobs().workplace(state.citizenId()));
                    if (post==null) continue;
                    var role=ColonySites.kind(post.getBlockState());
                    if (role==null || !citizen.professionId().equals(role.profession())) continue;
                    staffed.add(post.getBlockPos());
                    if (defender(role) && body instanceof colonyloom.minecraft.entity.CitizenEntity guard) {
                        protect(level,body,post.tier(),hall.knowledge(),book);
                    }
                }
                if (people.isEmpty()) continue;
                long now = level.getGameTime();
                boolean manage = hall.mayor()!=null && service.sites().settings().mayor();
                science.tick(service,level,colony.colonyId(),huts,staffed,doctor,people);
                int discoveries=book.complete.cardinality();
                int legacy=discoveries>=20?3:discoveries>=10?2:discoveries>=3?1:0;
                if (hall.knowledge()<legacy) hall.discover(now);
                int beds=0;
                for (var hut : huts) {
                    if (hut.stage()!=ColonyBlockEntity.teen_pro_YT_DONE) continue;
                    var kind = ColonySites.kind(hut.getBlockState());
                    if (kind==null) continue;
                    if (kind==RESIDENCE) beds+=FrontierRules.capacity(hut.tier(),hall.knowledge())+book.rank(Science.HOMES,0);
                }
                if (!waiting && manage && count<beds && now>=hall.arrival() && now%200<20) recruit(service,level,hall,count,beds);

            }
        }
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

    static boolean defender(ColonyBlockKind role) {
        return role==GUARD_TOWER || role==GATEHOUSE || role==BARRACKS || role==BARRACKS_TOWER;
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
