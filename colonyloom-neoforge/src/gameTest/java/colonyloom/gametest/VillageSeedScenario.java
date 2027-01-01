package colonyloom.gametest;

import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.minecraft.life.*;
import colonyloom.minecraft.life.block.*;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.neoforge.life.LifeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.*;
import static colonyloom.minecraft.life.block.ColonyBlockKind.*;

/** Check generated settlements first. Optional work trials then damage two blocks in this disposable world. */
final class VillageSeedScenario {
    private final Set<ChunkPos> tickets=new HashSet<>();
    private boolean finished;
    private VillageLocator.Site start;
    private UUID id;
    private boolean exploring;
    private int since;
    private final boolean walking="routes".equals(System.getProperty("colonyloom.seedExplore"));
    private final Map<UUID,BlockPos> initial=new HashMap<>();
    private final Map<UUID,Double> walks=new HashMap<>();
    private final Set<ChunkPos> covered=new HashSet<>();
    private final Set<String> activities=new TreeSet<>();
    private int nearestEdge=Integer.MAX_VALUE;
    private void movement(ServerLevel level,MinecraftLifeService service) {
        var zone=service.territory(id);
        for (var entity:level.getAllEntities()) if (entity instanceof CitizenEntity actor && actor.isAlive() && !actor.isQuarantined()) {
            var state=service.life().byBody(actor.citizenId());
            if (state==null || !state.colonyId().equals(id)) continue;
            var at=actor.blockPosition();
            var first=initial.computeIfAbsent(actor.citizenId(),key->at);
            walks.merge(actor.citizenId(),Math.hypot(at.getX()-first.getX(),at.getZ()-first.getZ()),Math::max);
            covered.add(new ChunkPos(at));
            if (state.activity()!=null && state.activity().performing()) activities.add(state.activity().activityId());
            if (state.citizenId().equals(staff.get(GUARD_TOWER))) {
                int edge=Math.min(Math.min(at.getX()-zone.minX(),zone.maxX()-at.getX()),Math.min(at.getZ()-zone.minZ(),zone.maxZ()-at.getZ()));
                if (edge>=0) nearestEdge=Math.min(nearestEdge,edge);
            }
        }
    }
    private void movementReport() {
        System.out.printf(Locale.ROOT,"WALK_RESULT total=%d moved4=%d moved12=%d moved24=%d max=%.1f chunks=%d guard_edge=%d activities=%s%n",
                walks.size(),walks.values().stream().filter(n->n>=4).count(),walks.values().stream().filter(n->n>=12).count(),
                walks.values().stream().filter(n->n>=24).count(),walks.values().stream().mapToDouble(x->x).max().orElse(0),
                covered.size(),nearestEdge,activities);
    }

    private void routes(MinecraftServer server,MinecraftLifeService service,int t) {
        if (began==0) {
            var level=server.overworld();
            var location=ColonyBlocks.loaded(level).stream().filter(h->id.equals(h.colony()) && ColonySites.kind(h.getBlockState())==RESIDENCE).findFirst().orElseThrow();
            var facing=location.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            var pos=location.getBlockPos();
            var origin=location.origin();
            level.setBlockAndUpdate(pos,ColonyBlocks.block(GUARD_TOWER).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing));
            var tower=(ColonyBlockEntity)level.getBlockEntity(pos);
            tower.anchor(origin);tower.colony(id);tower.stage(ColonyBlockEntity.teen_pro_YT_DONE);
            tower.improve();tower.improve();
            for (var c:service.registry().citizens(id)) {
                var state=service.life().byBody(c.citizenId());
                if (state==null || state.child() || !(service.entity(state.citizenId()) instanceof CitizenEntity actor)) continue;
                if (c.professionId()==null && !service.fillVacancy(id,c.citizenId(),GUARD_TOWER.profession())) continue;
                if (c.professionId()!=null && !c.professionId().equals(GUARD_TOWER.profession())) continue;
                if (!tower.assign(c.citizenId(),true)) continue;
                staff.put(GUARD_TOWER,state.citizenId());
                actor.inventory().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                state.timetable("SSSSSSWWWWWWWWWWWWWWWWSS");
                service.reschedule(state);
                break;
            }
            if (staff.isEmpty()) throw new IllegalStateException("guard not staffed");
            service.jobs().changed();
            server.tickRateManager().setTickRate(110f);
            level.setDayTime(2500);
            began=t;
        }
        if ((t-began)%20!=0) return;
        movement(server.overworld(),service);
        if ((t-began)%200==0) {
            var key=staff.get(GUARD_TOWER);
            var guard=(CitizenEntity)service.entity(key);
            var state=service.life().byBody(guard.citizenId());
            var action=state.activity();
            System.out.println("WATCH at="+guard.blockPosition()+" edge="+nearestEdge+" nav="+guard.getNavigation().getTargetPos()
                    +" status="+service.jobs().status(key)+" task="+(action==null?"-":action.activityId()+"/"+action.performing())
                    +" active="+service.body(key).present()+" tick="+guard.tickCount+" clock="+state.clock()
                    +" bounds="+service.territory(id));
        }
        if ((t-began)%800==0) movementReport();
        if (t-began>=4000) {
            boolean moved=walks.values().stream().filter(n->n>=12).count()>=3 && nearestEdge<=8;
            finish(server,(moved?"PASS":"FAIL")+" routes");
        }
    }

    private final boolean forestry="forestry".equals(System.getProperty("colonyloom.seedExplore"));
    private final boolean production=forestry || "industry".equals(System.getProperty("colonyloom.seedExplore"));
    private final Map<ColonyBlockKind,UUID> staff=new LinkedHashMap<>();
    private final Map<ColonyBlockKind,ColonyBlockEntity> workshops=new LinkedHashMap<>();
    private void runIndustry(MinecraftServer server,MinecraftLifeService service,int t) {
        var world=server.overworld();
        if (began==0) {
            began=t;
            server.tickRateManager().setTickRate(110f);
            world.setDayTime(2200);
            service.sites().settings(new ColonySites.Settings(2,false,false,200));
            var rooms=ColonyBlocks.loaded(world).stream().filter(h->id.equals(h.colony()) && ColonySites.kind(h.getBlockState())==RESIDENCE)
                    .sorted(Comparator.comparingLong(h->h.getBlockPos().asLong())).toList();
            var people=new ArrayList<>(service.registry().citizens(id));
            people.sort(Comparator.comparingInt(p->p.professionId()==null?1:0));
            int i=0;
            var shops=forestry ? List.of(LUMBERJACK,BLACKSMITH,CARPENTER_HUT,COURIER_HUT)
                    : List.of(GUARD_TOWER,BLACKSMITH,SMELTERY,CARPENTER_HUT,COURIER_HUT);
            for (var k:shops) {
                if (i>=rooms.size()) break;
                var home=rooms.get(i++);
                var pos=home.getBlockPos();
                var facing=home.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
                var origin=home.origin();
                world.setBlockAndUpdate(pos,ColonyBlocks.block(k).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing));
                var hut=(ColonyBlockEntity)world.getBlockEntity(pos);
                hut.anchor(origin);hut.colony(id);hut.stage(ColonyBlockEntity.teen_pro_YT_DONE);
                if (k!=LUMBERJACK) {hut.improve();hut.improve();}
                workshops.put(k,hut);
                if (k==SMELTERY) {
                    hut.basket().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RAW_IRON,16));
                    hut.basket().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL,2));
                }
                if (k==CARPENTER_HUT)
                    hut.basket().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG,8));
                for (var citizen:people) {
                    var who=service.life().byBody(citizen.citizenId());
                    if (who==null || who.child() || staff.containsValue(who.citizenId())) continue;
                    if (citizen.professionId()!=null && !citizen.professionId().equals(k.profession())) continue;
                    if (citizen.professionId()==null && !service.fillVacancy(id,citizen.citizenId(),k.profession())) continue;
                    if (!hut.assign(citizen.citizenId(),true)) throw new IllegalStateException("no room for "+k);
                    who.timetable("SSSSSSWWWWWWWWWWWWWWWWSS");
                    who.activity(null);who.rest(1_000_000);
                    service.reschedule(who);
                    service.life().changed(who.citizenId());
                    staff.put(k,who.citizenId());
                    var unit=(CitizenEntity)service.entity(who.citizenId());
                    unit.inventory().clearContent();
                    for (var slot:net.minecraft.world.entity.EquipmentSlot.values())
                        if (slot!=net.minecraft.world.entity.EquipmentSlot.BODY)
                            unit.setItemSlot(slot,net.minecraft.world.item.ItemStack.EMPTY);
                    break;
                }
                if (!staff.containsKey(k)) throw new IllegalStateException("cannot staff "+k);
            }
            service.jobs().changed();
            service.sites().restock(id);
            System.out.println("INDUSTRY_START "+staff.keySet());
        }
        if ((t-began)%20!=0) return;
        if (forestry) {
            var logger=(CitizenEntity)service.entity(staff.get(LUMBERJACK));
            var wood=service.life().state(staff.get(LUMBERJACK));
            var held=logger.inventory().getItems().stream().filter(s->s.is(net.minecraft.tags.ItemTags.AXES))
                    .findFirst().orElse(net.minecraft.world.item.ItemStack.EMPTY);
            var career=colonyloom.core.life.state.SkillTree.CRAFT;
            int smith=service.life().state(staff.get(BLACKSMITH)).experience().wins(career);
            int saw=service.life().state(staff.get(CARPENTER_HUT)).experience().wins(career);
            boolean cut=!held.isEmpty() && held.getDamageValue()>0
                    && workshops.get(LUMBERJACK).basket().getItems().stream().anyMatch(s->s.is(net.minecraft.tags.ItemTags.LOGS));
            if ((t-began)%400==0 || cut)
                System.out.println("FOREST_STEP "+(t-began)+" at="+logger.blockPosition()+" tool="+held+" wear="+held.getDamageValue()
                        +" cargo="+workshops.get(LUMBERJACK).basket().getItems().stream().filter(s->!s.isEmpty()).toList()
                        +" smith="+smith+" saw="+saw+" status="+service.jobs().status(wood.citizenId())
                        +" smith_stock="+workshops.get(BLACKSMITH).basket().getItems().stream().filter(s->!s.isEmpty()).toList());
            if (cut && smith>0 && saw>0) finish(server,"PASS forestry elapsed="+(t-began)+" axe="+held+" wear="+held.getDamageValue());
            else if (t-began>=10000) finish(server,"FAIL forestry cut="+cut+" smith="+smith+" saw="+saw);
            return;
        }
        var guard=(CitizenEntity)service.entity(staff.get(GUARD_TOWER));
        boolean armor=guard.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.IRON_CHESTPLATE);
        boolean sword=guard.inventory().getItems().stream().anyMatch(s->s.is(net.minecraft.tags.ItemTags.SWORDS));
        if ((t-began)%400==0 || armor && sword) {
            for (var e:staff.entrySet()) {
                var st=service.life().state(e.getValue());
                var actor=(CitizenEntity)service.entity(e.getValue());
                System.out.println("INDUSTRY_STEP "+(t-began)+" "+e.getKey()+" "+actor.blockPosition().toShortString()+" "+
                        (st.activity()==null?"idle":st.activity().activityId())+" status="+service.jobs().status(st.citizenId())
                        +" chest="+actor.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)+" cargo="+workshops.get(e.getKey()).basket().getItems().stream().filter(s->!s.isEmpty()).toList()
                        +" inv="+actor.inventory().getItems().stream().filter(s->!s.isEmpty()).toList()+" craft="+st.experience().wins(colonyloom.core.life.state.SkillTree.CRAFT)
                        +" haul="+st.experience().wins(colonyloom.core.life.state.SkillTree.LOGISTICS));
            }
        }
        if (armor && sword) {
            boolean made=List.of(BLACKSMITH,SMELTERY,CARPENTER_HUT).stream()
                    .allMatch(k->service.life().state(staff.get(k)).experience().wins(colonyloom.core.life.state.SkillTree.CRAFT)>0);
            int courier=staff.containsKey(COURIER_HUT)?service.life().state(staff.get(COURIER_HUT)).experience().wins(colonyloom.core.life.state.SkillTree.LOGISTICS):0;
            finish(server,(made?"PASS":"FAIL")+" industry guard="+armor+" sword="+sword+" made="+made+" courier="+courier+" elapsed="+(t-began));
        } else if (t-began>=10000) finish(server,"FAIL industry armor="+armor+" sword="+sword);
    }
    private final boolean sustained="tpsLong".equals(System.getProperty("colonyloom.seedExplore"));
    private final boolean townLoad=sustained || "tpsTown".equals(System.getProperty("colonyloom.seedExplore"));
    private final boolean measuring=townLoad || "tps".equals(System.getProperty("colonyloom.seedExplore"));
    private final Map<String,Integer> pauses=new TreeMap<>();
    private int peak, sampleTotal;
    private int plateau=-1, cursor, measured, low=1200, presentLow=1200, busySamples;
    private long wallStart;
    private final long[] nanos=new long[sustained?2000:500];
    private int sampleCount;
    private final Map<UUID,Integer> tickBaseline=new HashMap<>();
    private final Map<UUID,Long> clocks=new HashMap<>();
    private final Set<UUID> engaged=new HashSet<>(), employed=new HashSet<>();
    private boolean measure(MinecraftServer server,MinecraftLifeService service,int t) {
        var world=server.overworld();
        if (t==1) {
            for (int x=-4;x<4;x++) for (int z=-4;z<4;z++)
                force(world,(start.x()>>4)+x,(start.z()>>4)+z);
            world.setDayTime(2500);
        }
        if (townLoad && t==140) {
            runIndustry(server,service,t);
            server.tickRateManager().setTickRate(20f);
        }
        if (t<160) return false;
        int n=service.registry().citizens().size();
        if (n<1200 && plateau<0) {
            int before=n;
            for (int i=0;i<80 && n-before<10 && n<1200;i++) {
                int width=townLoad?64:88;
                if (cursor>=width*width) throw new IllegalStateException("no room for "+(1200-n));
                int index=cursor++*197%(width*width);
                int x=start.x()+index%width-width/2,z=start.z()+index/width-width/2;
                if (!world.isLoaded(new BlockPos(x,64,z))) continue;
                var p=new BlockPos(x,world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
                if (!world.isEmptyBlock(p) || !world.isEmptyBlock(p.above()) ||
                        !world.getBlockState(p.below()).isFaceSturdy(world,p.below(),net.minecraft.core.Direction.UP)) continue;
                var result=LifeCitizens.create(server,world,id,p);
                if (result.citizenId()==null) {
                    if (result.failure()!=null && result.failure().contains("capacity")) throw new IllegalStateException(n+" "+result.failure());
                    if (i==79) System.out.println("BENCH_REFUSED "+result.failure());
                    continue;
                }
                n++;
            }
            if (t%20==0) System.out.println("BENCH_LOAD tick="+t+" records="+n+" lives="+service.life().size()+" cursor="+cursor);
            return false;
        }
        if (plateau<0) plateau=t;
        if (t-plateau<200) return false;
        if (wallStart==0 && service.life().size()<1200 && t-plateau<1100) return false;
        int elapsed=t-plateau;
        if (wallStart!=0 && measured%100==99) {
            var samples=server.getTickTimesNanos();
            System.arraycopy(samples,0,nanos,measured-99,100);
            System.out.printf(Locale.ROOT,"BENCH_WINDOW ticks=%d mean_ms=%.2f%n",measured+1,Arrays.stream(samples).average().orElseThrow()/1e6);
        }
        if (wallStart==0 || measured%20==19) {
            if (wallStart!=0) movement(world,service);
            int live=0,present=0,working=0;
            for (var unit:world.getAllEntities()) if (unit instanceof CitizenEntity actor && unit.isAlive() && !actor.isQuarantined()) {
                live++;
                var key=actor.citizenId();
                var st=service.life().byBody(key);
                if (st==null || st.deceased()) continue;
                var body=service.body(st.citizenId());
                if (wallStart==0) {
                    tickBaseline.put(key,actor.tickCount);
                    clocks.put(key,st.clock());
                }
                if (body==null || !body.present()) {
                    if (wallStart!=0) {
                        var coverage=service.coverage(key);
                        pauses.merge(coverage==null?"missing":coverage.state()+"/"+coverage.reason()+" ready="+coverage.ready(),1,Integer::sum);
                    }
                    continue;
                }
                present++;
                if (st.activity()!=null) {
                    engaged.add(key);
                    if (st.activity().activityId().contains(":work_")) employed.add(key);
                    working++;
                }
            }
            if (wallStart==0 && present<1200 && elapsed<1000) return false;
            low=Math.min(low,live);
            presentLow=Math.min(presentLow,present);
            if (wallStart==0) {
                System.out.println("BENCH_START tick="+t+" loaded="+live+" present="+present+" rate="+server.tickRateManager().tickrate());
                wallStart=System.nanoTime();
                return false;
            }
            sampleCount++;
            busySamples+=working;
            sampleTotal+=present;peak=Math.max(peak,present);
        }
        if (++measured<nanos.length) return false;
        double seconds=(System.nanoTime()-wallStart)/1e9;
        Arrays.sort(nanos);
        int ticking=0,simulating=0;
        for (var unit:world.getAllEntities()) if (unit instanceof CitizenEntity actor && unit.isAlive() && !actor.isQuarantined()) {
            var key=actor.citizenId();
            if (actor.tickCount-tickBaseline.getOrDefault(key,actor.tickCount)>=measured-1) ticking++;
            var st=service.life().byBody(key);
            if (st!=null && st.clock()>clocks.getOrDefault(key,Long.MAX_VALUE)) simulating++;
        }
        System.out.printf(Locale.ROOT,"BENCH_RESULT ticks=%d sec=%.3f tps=%.3f avg_ms=%.3f p50_ms=%.3f p95_ms=%.3f p99_ms=%.3f max_ms=%.3f over50=%d live_min=%d present_min=%d ticking=%d minds=%d activity=%d avg_activity=%.1f jobs=%d heap=%d%n",
                measured,seconds,measured/seconds,Arrays.stream(nanos).average().orElseThrow()/1e6,nanos[measured/2-1]/1e6,nanos[measured*95/100-1]/1e6,nanos[measured*99/100-1]/1e6,
                nanos[measured-1]/1e6,Arrays.stream(nanos).filter(v->v>50_000_000L).count(),low,presentLow,ticking,simulating,engaged.size(),busySamples/(double)sampleCount,employed.size(),
                (Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())>>20);
        movementReport();
        System.out.println("BENCH_ADMISSION peak="+peak+" mean="+(sampleTotal/(double)sampleCount)+" paused_samples="+pauses);
        return ticking==1200 && low==1200 && presentLow==1200 && simulating==1200;
    }
    private final boolean alarm="alarm".equals(System.getProperty("colonyloom.seedExplore"));
    private CitizenEntity watchman,bystander;
    private net.minecraft.world.entity.monster.Pillager raider;
    private boolean fled,responded;
    private int hitsAtStart;
    private void alarm(MinecraftServer server,MinecraftLifeService service,int t) {
        var world=server.overworld();
        if (began==0) {
            began=t;
            server.tickRateManager().setTickRate(90f);
            server.setDifficulty(net.minecraft.world.Difficulty.NORMAL,true);
            world.setDayTime(3500);
            var mid=new BlockPos(start.x(),world.getHeight(Heightmap.Types.MOTION_BLOCKING,start.x(),start.z())+15,start.z());
            var floor=net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            for (int x=-10;x<=10;x++) for (int z=-8;z<=8;z++) {
                world.setBlockAndUpdate(mid.offset(x,-1,z),floor);
                if (Math.abs(x)==10 || Math.abs(z)==8)
                    for (int height=0;height<2;height++) world.setBlockAndUpdate(mid.offset(x,height,z),floor);
            }
            for (var c:service.registry().citizens(id)) {
                if (c.professionId()!=null) continue;
                var state=service.life().byBody(c.citizenId());
                if (state==null || state.child() || !(service.entity(state.citizenId()) instanceof CitizenEntity actor)) continue;
                state.rest(1_000_000);
                state.activity(null);
                service.reschedule(state);
                if (watchman==null) {
                    if (!service.fillVacancy(id,c.citizenId(),GUARD_TOWER.profession())) continue;
                    watchman=actor;
                    actor.inventory().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                    actor.teleportTo(mid.getX()-5.5,mid.getY(),mid.getZ()+.5);
                    hitsAtStart=state.experience().wins(colonyloom.core.life.state.SkillTree.COMBAT);
                } else {
                    bystander=actor;
                    actor.teleportTo(mid.getX()+2.5,mid.getY(),mid.getZ()+.5);
                    break;
                }
            }
            if (watchman==null || bystander==null) throw new IllegalStateException("guard and civilian required");
            raider=net.minecraft.world.entity.EntityType.PILLAGER.create(world);
            if (raider==null) throw new IllegalStateException("pillager");
            raider.setNoAi(true);
            raider.setPersistenceRequired();
            raider.moveTo(mid.getX()+.5,mid.getY(),mid.getZ()+.5,0,0);
            if (!world.addFreshEntity(raider)) throw new IllegalStateException("raider");
            bystander.hurt(world.damageSources().mobAttack(raider),2);
            return;
        }
        var state=service.life().byBody(watchman.citizenId());
        var action=state.activity();
        if (action!=null && action.activityId().equals("colonyloom:respond_alarm")) responded=true;
        if (bystander.survival().active() && bystander.distanceToSqr(raider)>16) fled=true;
        int hits=state.experience().wins(colonyloom.core.life.state.SkillTree.COMBAT)-hitsAtStart;
        if ((t-began)%100==0) System.out.println("VILLAGE_ALARM guard="+watchman.blockPosition()+" act="+(action==null?"-":action.activityId())
                +" hp="+raider.getHealth()+" fleeGuard="+watchman.survival().active()
                +" profession="+service.body(state.citizenId()).professionId()+" sick="+colonyloom.gameplay.life.HealthEngine.needsCare(state)
                +" gear="+watchman.inventory().getItems().stream().filter(i->!i.isEmpty()).toList()
                +" watchHp="+watchman.getHealth()+" conditions="+state.conditions().stream().map(c->c.disease().id()+"/"+c.severity()).toList()+" fled="+fled+" responded="+responded+" hits="+hits);
        if (!raider.isAlive() || t-began>=1200) {
            boolean pass=fled && responded && hits>0 && raider.isDeadOrDying() && bystander.isAlive() && watchman.isAlive();
            finish(server,(pass?"PASS":"FAIL")+" alarm fled="+fled+" responded="+responded+" hits="+hits+" ticks="+(t-began));
        }
    }
    private final boolean observe="mind".equals(System.getProperty("colonyloom.seedExplore"));
    private final Map<UUID,Set<String>> performed=new LinkedHashMap<>();
    private final Set<String> interests=new HashSet<>();
    private final Set<String> duties=new HashSet<>();
    private final Set<UUID> learned=new HashSet<>(),slept=new HashSet<>(),awake=new HashSet<>();
    private int began;
    private void observeVillage(MinecraftServer server,MinecraftLifeService service,int t) {
        var level=server.overworld();
        if (began==0) {
            began=t;
            server.tickRateManager().setTickRate(180f);
            level.setDayTime(3000);
        }
        int elapsed=t-began;
        if (elapsed==2300) level.setDayTime(12700);
        if (elapsed==4700) level.setDayTime(18100);
        if (elapsed==6500) level.setDayTime(3000);
        if (elapsed%20!=0) return;
        for (var c:service.registry().citizens(id)) {
            var st=service.life().byBody(c.citizenId());
            if (st==null || !(service.entity(st.citizenId()) instanceof CitizenEntity actor)) continue;
            var key=st.citizenId();
            interests.add(colonyloom.gameplay.life.DailyLife.favorite(st).name());
            if (st.nextPractice()>0) learned.add(key);
            if (elapsed>=4700 && actor.isSleeping() && actor.getSleepingPos().isPresent()) slept.add(key);
            if (elapsed>=6700 && slept.contains(key) && !actor.isSleeping()) awake.add(key);
            var active=st.activity();
            if (active!=null && active.performing()) {
                var what=active.activityId().substring(active.activityId().indexOf(':')+1);
                performed.computeIfAbsent(key,k->new TreeSet<>()).add(what);
                if (what.startsWith("work_")) duties.add(what);
            }
            if (elapsed%600==0) {
                var card=LifeCards.card(service,key,actor.getId(),true);
                if (card==null) throw new IllegalStateException("card");
            }
        }
        if (elapsed%1000==0) System.out.println("VILLAGE_MINDS elapsed="+elapsed+" skills="+learned.size()+" sleep="+slept.size()+" awake="+awake.size()+" act="+performed.values());
        if (elapsed<7800) return;
        int useful=0;
        for (var entries:performed.values()) {
            if (entries.stream().anyMatch(a->colonyloom.gameplay.life.DailyLife.hobby("colonyloom:"+a)!=null)) useful++;
            System.out.println("VILLAGE_DAY "+entries);
        }
        System.out.println("VILLAGE_SUMMARY interests="+interests+" hobbyists="+useful+" learned="+learned.size()+" slept="+slept.size()+" woke="+awake.size()+" jobs="+duties);
        finish(server,(useful>=2 && learned.size()>=2 && !slept.isEmpty() && !awake.isEmpty()?"PASS":"FAIL")+" daily life");
    }
    private ColonyBlockEntity repair;
    private BlockPos hole,roof;
    private int workSince,night;
    private final boolean upgrade="upgrade".equals(System.getProperty("colonyloom.seedExplore"));
    private final boolean house=upgrade || "house".equals(System.getProperty("colonyloom.seedExplore"));
    private int upgradeStart,bricks;
    private net.minecraft.world.Container ironBin;
    private boolean ironInTransit;

    private void beginUpgrade(MinecraftServer server,MinecraftLifeService service,int t) {
        var world=server.overworld();
        var hall=ColonyBlocks.loaded(world).stream().filter(h->id.equals(h.colony()) && ColonySites.kind(h.getBlockState())==TOWN_HALL)
                .findFirst().orElseThrow();
        var face=hall.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var at=hall.origin().relative(face).relative(face.getClockWise(),2);
        world.setBlockAndUpdate(at,net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
        ironBin=(net.minecraft.world.Container)world.getBlockEntity(at);
        ironBin.setItem(0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT,4));
        bricks=Renovation.work(RESIDENCE.plan(),1).size();
        auditDepot.setItem(0,new net.minecraft.world.item.ItemStack(Renovation.block(1),bricks));
        for (var c:service.registry().citizens(id)) if (BUILDER_HUT.profession().equals(c.professionId())) {
            var st=service.life().byBody(c.citizenId());
            var actor=(CitizenEntity)service.entity(st.citizenId());
            actor.inventory().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WOODEN_PICKAXE));
            st.rest(1_000_000);
        }
        world.setDayTime(2700);
        service.sites().restock(id);
        if (!service.sites().order(world,repair)) throw new IllegalStateException("upgrade order");
        repair.upgradeIron(4);
        upgradeStart=t;
        System.out.println("UPGRADE_START bricks="+bricks+" ironDepot="+at);
    }

    private void upgradeWork(MinecraftServer server,MinecraftLifeService service,int t) {
        var world=server.overworld();
        var iron=net.minecraft.world.item.Items.IRON_INGOT;
        var stone=Renovation.block(1);
        int blocks=auditDepot.countItem(stone);
        int paid=ironBin.countItem(iron);
        int turn=ColonySites.turns(repair.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING));
        for (var detail:Renovation.work(RESIDENCE.plan(),1)) {
            var c=detail.cell();
            var at=ColonySites.world(repair.origin(),turn,c.x(),c.y(),c.z());
            if (world.getBlockState(at).getBlock().asItem()==stone) blocks++;
        }
        for (var c:service.registry().citizens(id)) if (BUILDER_HUT.profession().equals(c.professionId())) {
            var st=service.life().byBody(c.citizenId());
            var actor=(CitizenEntity)service.entity(st.citizenId());
            paid+=actor.inventory().countItem(iron);
            blocks+=actor.inventory().countItem(stone);
            if (actor.inventory().countItem(iron)>0) ironInTransit=true;
        }
        boolean done=repair.stage()==ColonyBlockEntity.teen_pro_YT_DONE;
        if (paid!=(done?0:4) || blocks!=bricks) throw new IllegalStateException("upgrade balance "+paid+" "+blocks+"/"+bricks);
        int elapsed=t-upgradeStart;
        if (elapsed%300==0) System.out.println("UPGRADE_STEP elapsed="+elapsed+" cursor="+repair.progress()+" missing="+repair.missing()+" inTransit="+ironInTransit);
        if (done) finish(server,(ironInTransit && repair.tier()==2 && repair.progress()==bricks?"PASS":"FAIL")
                +" upgrade tier="+repair.tier()+" masonry="+bricks+" iron=4 inTransit="+ironInTransit);
        else if (elapsed>6000) finish(server,"FAIL upgrade timeout "+repair.missing());
    }
    private final Map<BuildMaterial,Integer> houseCost=new EnumMap<>(BuildMaterial.class);
    private int houseBags,houseSamples;
    private void houseStart(ServerLevel level,MinecraftLifeService service) {
        repair.caravan().clearContent();
        var hall=repair;
        repair=ColonyBlocks.loaded(level).stream().filter(h->id.equals(h.colony()) && ColonySites.kind(h.getBlockState())==RESIDENCE)
                .min(Comparator.comparingLong(h->(long)h.origin().distSqr(hall.origin()))).orElseThrow();
        var kind=RESIDENCE;
        var face=repair.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        int turn=ColonySites.turns(face);
        var bounds=ColonySites.box(repair.origin(),turn,kind.plan(),0);
        for (var at:BlockPos.betweenClosed(new BlockPos(bounds.minX(),bounds.minY(),bounds.minZ()),
                new BlockPos(bounds.maxX(),bounds.maxY(),bounds.maxZ()))) {
            if (at.equals(repair.getBlockPos())) continue;
            if (level.getBlockEntity(at) instanceof net.minecraft.world.Container c) c.clearContent();
            var block=at.getY()==bounds.minY()?net.minecraft.world.level.block.Blocks.DIRT:net.minecraft.world.level.block.Blocks.AIR;
            level.setBlock(at,block.defaultBlockState(),2|16|32);
        }
        repair.stage(ColonyBlockEntity.teen_pro_YT_IDLE);
        var bin=repair.origin().relative(face).relative(face.getClockWise(),2);
        level.setBlockAndUpdate(bin,net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
        auditDepot=(net.minecraft.world.Container)level.getBlockEntity(bin);
        service.sites().restock(id);
        level.setDayTime(2700);
        System.out.println("HOUSE_START site="+repair.origin()+" bin="+bin+" facing="+face);
    }

    private void houseWork(MinecraftServer server,MinecraftLifeService service,int t) {
        var world=server.overworld();
        if (upgradeStart!=0) {upgradeWork(server,service,t);return;}
        var plan=RESIDENCE.plan();
        int elapsed=t-workSince;
        boolean done=repair.stage()==ColonyBlockEntity.teen_pro_YT_DONE;
        if (elapsed%10!=0 && !done) return;
        var bill=service.sites().status(world,repair);
        if (elapsed%300==0 || done) {
            System.out.println("HOUSE_STEP elapsed="+elapsed+" installed="+bill.done()+"/"+bill.total()+" cursor="+repair.progress()
                    +" missing="+repair.missing()+" skipped="+repair.skipped()+" stock="+bill.stock()+" bags="+bill.carried()
                    +" remaining="+bill.needed());
            for (var c:service.registry().citizens(id)) if (BUILDER_HUT.profession().equals(c.professionId())) {
                var st=service.life().byBody(c.citizenId());
                var actor=(CitizenEntity)service.entity(st.citizenId());
                System.out.println("HOUSE_AI "+actor.blockPosition()+" nav="+actor.getNavigation().getTargetPos()+" act="+
                        (st.activity()==null?"-":st.activity().activityId()+"/"+st.activity().performing())+" items="+
                        actor.inventory().getItems().stream().filter(s->!s.isEmpty()).toList());
            }
        }
        if (houseCost.isEmpty()) {
            if (bill.done()!=0 || done) throw new IllegalStateException("before delivery "+bill);
            if (elapsed<280 || bill.missing()==null) {
                if (elapsed>=2100) throw new IllegalStateException("no request for first block");
                return;
            }
            if (!bill.needed().equals(plan.materials(0)) || !bill.stock().isEmpty() || !bill.carried().isEmpty())
                throw new IllegalStateException("wrong initial bill "+bill);
            int i=0;
            houseCost.putAll(bill.needed());
            for (var e:houseCost.entrySet()) {
                var item=ColonyMaterials.free(e.getKey());
                for (int n=e.getValue();n>0;n-=item.getDefaultInstance().getMaxStackSize())
                    auditDepot.setItem(i++,new net.minecraft.world.item.ItemStack(item,Math.min(item.getDefaultInstance().getMaxStackSize(),n)));
            }
            auditDepot.setChanged();
            System.out.println("HOUSE_PROVIDED "+houseCost);
            return;
        }
        int turn=ColonySites.turns(repair.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING));
        for (var entry:houseCost.entrySet()) {
            var key=entry.getKey();
            var item=ColonyMaterials.free(key);
            int installed=0,held=0;
            for (var cell:plan.cells()) if (cell.material()==key) {
                var at=ColonySites.world(repair.origin(),turn,cell.x(),cell.y(),cell.z());
                if (world.getBlockState(at).getBlock().asItem()==item) installed++;
            }
            for (var c:service.registry().citizens(id)) if (service.entity(c.citizenId()) instanceof CitizenEntity actor)
                held+=actor.inventory().countItem(item);
            int stock=auditDepot.countItem(item);
            if (held+stock+installed!=entry.getValue() || done && installed!=entry.getValue())
                throw new IllegalStateException("balance "+key+" placed="+installed+" chest="+stock+" bag="+held+" expected="+entry.getValue());
            if (!done && (bill.placed().getOrDefault(key,0)!=installed || bill.needed().getOrDefault(key,0)!=entry.getValue()-installed
                    || bill.stock().getOrDefault(key,0)!=stock || bill.carried().getOrDefault(key,0)>held))
                throw new IllegalStateException("inconsistent stock "+key+" "+bill);
            if (held>0 && bill.carried().getOrDefault(key,0)>0) houseBags++;
        }
        houseSamples++;
        if (done && upgrade && houseBags>0 && repair.skipped()==0) {
            System.out.println("HOUSE_COMPLETE blocks="+plan.blocks()+" bag_checks="+houseBags+" samples="+houseSamples+" elapsed="+elapsed);
            beginUpgrade(server,service,t);
        } else if (done) finish(server,(houseBags>0 && repair.skipped()==0?"PASS":"FAIL")+" house blocks="+plan.blocks()+" bag_checks="+houseBags+" samples="+houseSamples+" elapsed="+elapsed);
        else if (elapsed>12000) finish(server,"FAIL house timeout "+repair.missing());
    }

    private final boolean packed="packed".equals(System.getProperty("colonyloom.seedExplore"));
    private final boolean partial=packed || "partial".equals(System.getProperty("colonyloom.seedExplore"));
    private final boolean audit=partial || "ledger".equals(System.getProperty("colonyloom.seedExplore"));
    private BlockPos stoneGap;
    private boolean issuedStone;
    private int auditPhase, auditSince;
    private net.minecraft.world.Container auditDepot;
    private void auditStart(ServerLevel level,MinecraftLifeService service,int rotation) {
        var cells=TOWN_HALL.plan().cells().stream().filter(c->c.material()==BuildMaterial.LOG && c.y()==0)
                .map(c->ColonySites.world(repair.origin(),rotation,c.x(),c.y(),c.z())).toList();
        hole=cells.getFirst();
        roof=cells.get(1);
        if (partial) {
            var stone=TOWN_HALL.plan().cells().stream().filter(c->c.y()==0 && c.material()==BuildMaterial.STONE).findFirst().orElseThrow();
            stoneGap=ColonySites.world(repair.origin(),rotation,stone.x(),stone.y(),stone.z());
            level.removeBlock(stoneGap,false);
        }
        repair.caravan().clearContent();
        var face=repair.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var bin=repair.origin().relative(face).relative(face.getClockWise(),2);
        if (!level.getBlockState(bin).canBeReplaced()) throw new IllegalStateException("test barrel position occupied "+bin);
        level.setBlockAndUpdate(bin,net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
        auditDepot=(net.minecraft.world.Container)level.getBlockEntity(bin);
        service.sites().restock(id);
        level.setDayTime(2900);
    }
    private void auditWork(MinecraftServer server,MinecraftLifeService service,int t) {
        var level=server.overworld();
        var log=net.minecraft.world.item.Items.OAK_LOG;
        int filled=(level.getBlockState(hole).is(net.minecraft.tags.BlockTags.LOGS)?1:0)
                +(level.getBlockState(roof).is(net.minecraft.tags.BlockTags.LOGS)?1:0);
        int held=0;
        for (var c:service.registry().citizens(id)) if (service.entity(c.citizenId()) instanceof CitizenEntity actor)
            held+=actor.inventory().countItem(log);
        int stock=auditDepot.countItem(log);
        if ((t-workSince)%200==0) System.out.println("LEDGER tick="+(t-workSince)+" phase="+auditPhase+" set="+filled+
                " stored="+stock+" held="+held+" waiting="+repair.missing()+" cursor="+repair.progress());
        int expected=switch(auditPhase) {case 1->1;case 3->2;default->0;};
        if (held+filled+stock!=expected) throw new IllegalStateException("material balance "+held+"+"+filled+"+"+stock+" vs "+expected);
        if (repair.stage()==ColonyBlockEntity.teen_pro_YT_DONE) {
            finish(server,(auditPhase==3 && filled==2 && held+stock==0?"PASS":"FAIL")+" ledger installed="+filled+" balance="+(stock+held));
            return;
        }
        if (t-workSince>6500) {finish(server,"FAIL ledger phase="+auditPhase+" reason="+repair.missing());return;}
        if (auditPhase==0 && BuildMaterial.LOG.id().equals(repair.missing()) && t-workSince>=240) {
            var st=service.sites().status(level,repair);
            if (st.stock().getOrDefault(BuildMaterial.LOG,0)!=0 || st.needed().getOrDefault(BuildMaterial.LOG,0)!=2)
                throw new IllegalStateException("bad initial estimate "+st);
            if (partial) {
                if (!issuedStone) {
                    if (!level.isEmptyBlock(stoneGap)) throw new IllegalStateException("unexpected masonry");
                    if (packed) for (var c:service.registry().citizens(id)) if (BUILDER_HUT.profession().equals(c.professionId())) {
                        var actor=(CitizenEntity)service.entity(service.life().byBody(c.citizenId()).citizenId());
                        var bag=actor.inventory();
                        for (int slot=0;slot<bag.getContainerSize();slot++)
                            bag.setItem(slot,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT,64));
                        System.out.println("PACKED slots="+bag.getContainerSize());
                    }
                    auditDepot.setItem(1,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE));
                    issuedStone=true;
                    return;
                }
                if (level.isEmptyBlock(stoneGap)) return;
                if (!level.getBlockState(stoneGap).is(net.minecraft.world.level.block.Blocks.COBBLESTONE)
                        || !auditDepot.getItem(1).isEmpty()) throw new IllegalStateException("stone balance");
                int unloaded=auditDepot.countItem(net.minecraft.world.item.Items.DIRT);
                if (packed && unloaded<64) throw new IllegalStateException("builder did not unload");
                System.out.println("PARTIAL masonry=1 logs=0 next="+repair.missing()+" unloaded="+unloaded);
            }
            auditDepot.setItem(0,new net.minecraft.world.item.ItemStack(log,1));
            auditDepot.setChanged();
            auditPhase=1;
        } else if (auditPhase==1 && filled==1 && BuildMaterial.LOG.id().equals(repair.missing())) {
            level.removeBlock(level.isEmptyBlock(hole)?roof:hole,false);
            var st=service.sites().status(level,repair);
            System.out.println("LEDGER removed_previous need="+st.needed().getOrDefault(BuildMaterial.LOG,0)+" expected=2 placed="+st.placed().getOrDefault(BuildMaterial.LOG,0));
            if (st.needed().getOrDefault(BuildMaterial.LOG,0)!=2) throw new IllegalStateException("previous hole missing from estimate");
            auditSince=t;
            auditPhase=2;
        } else if (auditPhase==2 && t-auditSince>=180) {
            auditDepot.setItem(0,new net.minecraft.world.item.ItemStack(log,2));
            auditDepot.setChanged();
            auditPhase=3;
        }
    }

    private final boolean rebuild="build".equals(System.getProperty("colonyloom.seedExplore"));
    private final boolean crew="crew".equals(System.getProperty("colonyloom.seedExplore"));
    private final Map<UUID,Integer> experience=new HashMap<>();
    private final boolean supply="supply".equals(System.getProperty("colonyloom.seedExplore"));
    private ColonyBlockEntity saw;
    private UUID supplier,requester;
    private int initialWidth;
    private int width(MinecraftLifeService service) {
        var t=service.registry().colony(id).territory();
        return t.maxX()-t.minX()+1;
    }
    private void startWork(MinecraftServer server,MinecraftLifeService service) {
        var level=server.overworld();
        server.tickRateManager().setTickRate(100f);
        level.setDayTime(1700);
        service.sites().settings(new ColonySites.Settings(2,false,false,200));
        for (var entry:ColonyBlocks.loaded(level))
            if (id.equals(entry.colony()) && ColonySites.kind(entry.getBlockState())==TOWN_HALL) repair=entry;
        if (repair==null) throw new IllegalStateException("hall not loaded");
        int rotation=ColonySites.turns(repair.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING));
        var plank=TOWN_HALL.plan().cells().stream().filter(c->c.y()==0 && c.material()==BuildMaterial.LOG).findFirst().orElseThrow();
        var top=TOWN_HALL.plan().cells().stream().filter(c->c.material()==BuildMaterial.STAIRS)
                .max(Comparator.comparingInt(colonyloom.core.life.structure.BuildCell::y)).orElseThrow();
        hole=ColonySites.world(repair.origin(),rotation,plank.x(),plank.y(),plank.z());
        roof=ColonySites.world(repair.origin(),rotation,top.x(),top.y(),top.z());
        if (house) houseStart(level,service);
        else {
            if (audit) auditStart(level,service,rotation);
            level.removeBlock(hole,false);
            level.removeBlock(roof,false);
        }
        initialWidth=width(service);
        if (rebuild) {
            level.setBlockAndUpdate(hole,net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
            repair.stage(ColonyBlockEntity.teen_pro_YT_IDLE);
        }
        var workshop=ColonyBlocks.loaded(level).stream().filter(e->id.equals(e.colony())
                && ColonySites.kind(e.getBlockState())==BUILDER_HUT).findFirst().orElseThrow();
        ColonyBlockEntity second=null;
        if (supply) {
            var room=ColonyBlocks.loaded(level).stream().filter(e->id.equals(e.colony())
                    && ColonySites.kind(e.getBlockState())==RESIDENCE).min(Comparator.comparingLong(e->(long)e.getBlockPos().distSqr(repair.getBlockPos()))).orElseThrow();
            var facing=room.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            var p=room.getBlockPos();
            var origin=room.origin();
            level.setBlockAndUpdate(p,ColonyBlocks.block(LUMBERJACK).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing));
            saw=(ColonyBlockEntity)level.getBlockEntity(p);
            saw.colony(id);saw.anchor(origin);saw.stage(ColonyBlockEntity.teen_pro_YT_DONE);
            saw.basket().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG));
            var supplies=repair.caravan();
            for (int i=0;i<supplies.getContainerSize();i++) if (supplies.getItem(i).is(net.minecraft.tags.ItemTags.PLANKS))
                supplies.removeItemNoUpdate(i);
            var board=TOWN_HALL.plan().cells().stream().filter(c->c.material()==BuildMaterial.PLANKS && c.y()>=0).findFirst().orElseThrow();
            hole=ColonySites.world(repair.origin(),rotation,board.x(),board.y(),board.z());
            level.removeBlock(hole,false);
            service.sites().restock(id);
            service.jobs().changed();
            level.setDayTime(3400);
        }
        if (crew) {
            // Isolate sharing a job from stock deliveries. Use a second work post and issue materials to both.
            BlockPos post=workshop.getBlockPos().above();
            if (!level.isEmptyBlock(post)) throw new IllegalStateException("test workshop space");
            level.setBlockAndUpdate(post,workshop.getBlockState());
            second=(ColonyBlockEntity)level.getBlockEntity(post);
            second.colony(id);
            second.stage(ColonyBlockEntity.teen_pro_YT_DONE);
            for (var cell:TOWN_HALL.plan().cells()) {
                if (cell.material()!=BuildMaterial.STAIRS && cell.material()!=BuildMaterial.LOG) continue;
                var at=ColonySites.world(repair.origin(),rotation,cell.x(),cell.y(),cell.z());
                if (level.getBlockEntity(at)==null) level.removeBlock(at,false);
            }
        }
        int n=0;
        for (var c:service.registry().citizens(id)) {
            if (c.professionId()!=null || n>=2) continue;
            var state=service.life().byBody(c.citizenId());
            if (state==null || state.child() || state.citizenId().equals(repair.mayor())
                    || !(service.entity(state.citizenId()) instanceof CitizenEntity actor)) continue;
            if (audit || house) {
                state.timetable("SSSSSSWWWWWWWWWWWWWWWWSS");
                state.rest(1_000_000);
                state.activity(null);
                actor.inventory().clearContent();
                service.reschedule(state);
                service.life().changed(state.citizenId());
            }
            if (crew) {
                state.rest(1_000_000);
                state.activity(null);
                service.life().changed(state.citizenId());
                experience.put(c.citizenId(),state.xp(colonyloom.core.life.content.Skill.CONSTRUCTION));
                actor.inventory().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG,64));
                actor.inventory().addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_STAIRS,64));
            }
            if (supply) {
                state.timetable("SSSSSSWWWWWWWWWWWWLLLLSS");
                state.rest(1_000_000);
                state.activity(null);
                service.life().changed(state.citizenId());
                if (n==1) {
                    if (!service.fillVacancy(id,c.citizenId(),LUMBERJACK.profession()) || !saw.assign(c.citizenId(),true))
                        throw new IllegalStateException("sawmill staffing");
                    supplier=state.citizenId();
                    n++;
                    continue;
                }
                requester=state.citizenId();
            }
            var result=service.fillVacancy(id,c.citizenId(),BUILDER_HUT.profession());
            if (!result) throw new IllegalStateException("hire failed");
            boolean pinned=workshop.assign(c.citizenId(),true);
            if (crew && !pinned && !second.assign(c.citizenId(),true)) throw new IllegalStateException("second job");
            if (pinned!=(n==0)) throw new IllegalStateException("workshop capacity");
            System.out.println("VILLAGE_HIRE "+result+" pinned="+pinned);
            n++;
        }
        if (n!=2) throw new IllegalStateException("not enough workers");
        if (!service.sites().order(level,repair)) throw new IllegalStateException("repair order");
        workSince=server.getTickCount();
        System.out.println("VILLAGE_JOB holes="+hole+" "+roof+" workers="+n);
    }
    private void checkWork(MinecraftServer server,MinecraftLifeService service,int t) {
        var level=server.overworld();
        if (night==0) {
            if (t%200==0) {
                if (supply) {
                    var tab=LifeCards.card(service,supplier,-1,false).tabs().get(6);
                    var builder=service.life().state(requester);
                    System.out.println("VILLAGE_CLIENT job="+service.job(requester)+" illness="+builder.conditions().stream()
                            .map(c->c.disease().id()+"/"+c.severity()).toList()+" act="+(builder.activity()==null?"-":builder.activity().activityId()));
                    var person=service.life().state(supplier);
                    var current=person.activity();
                    System.out.println("VILLAGE_ORDER actor="+service.entity(supplier).blockPosition()+" job="+service.job(supplier)
                            +" age="+person.years(service.life().settings().ticksPerYear())+" hygiene="+person.hygiene()
                            +" sick="+colonyloom.gameplay.life.HealthEngine.needsCare(person)
                            +" conditions="+person.conditions().stream().map(c->c.disease().id()+"/"+c.severity()).toList()+" act="+(current==null?"-":current.activityId()));
                    System.out.println("VILLAGE_SUPPLY plan="+tab.lines()+" status="+service.jobs().status(supplier)
                            +" cargo="+saw.basket().getItems().stream().filter(stack->!stack.isEmpty()).toList());
                }
                System.out.println("VILLAGE_WORK progress="+repair.progress()+" need="+repair.missing()+" floor="+level.getBlockState(hole)+" roof="+level.getBlockState(roof));
                for (var u:level.getAllEntities()) if (u instanceof CitizenEntity c) {
                    var life=service.life().byBody(c.citizenId());
                    System.out.println("VILLAGE_AI "+c.blockPosition()+" life="+(life==null?"null":life.activity()==null?"idle":life.activity().activityId()+" "+life.activity().performing()));
                }
            }
            if (repair.stage()==ColonyBlockEntity.teen_pro_YT_DONE) {
                if (level.isEmptyBlock(hole) || level.isEmptyBlock(roof)) {finish(server,"FAIL partial repair");return;}
                if (supply) {
                    var helper=service.life().state(supplier);
                    int debt=service.life().state(requester).obligations().getOrDefault(supplier,0);
                    var xp=helper.experience();
                    if (debt<1 || !level.getBlockState(hole).is(net.minecraft.tags.BlockTags.PLANKS)
                            || xp.wins(colonyloom.core.life.state.SkillTree.CRAFT)<1) {
                        finish(server,"FAIL no verified delivery");return;
                    }
                    finish(server,"PASS real plank delivery debt="+debt+" ticks="+(t-workSince));
                    return;
                }
                if (crew) for (var entry:experience.entrySet()) {
                    int blocks=service.life().byBody(entry.getKey()).xp(colonyloom.core.life.content.Skill.CONSTRUCTION)-entry.getValue();
                    System.out.println("VILLAGE_CONTRIBUTION placed="+blocks);
                    if (blocks<=0) throw new IllegalStateException("no contribution");
                }
                if (level.getBlockState(hole).is(net.minecraft.world.level.block.Blocks.DIRT))
                    throw new IllegalStateException("did not clear");
                if (rebuild!=(width(service)>initialWidth)) throw new IllegalStateException("unexpected growth "+width(service));
                System.out.println("VILLAGE_WIDTH before="+initialWidth+" after="+width(service)+" rebuild="+rebuild);
                System.out.println("VILLAGE_REPAIRED elapsed="+(t-workSince)+" holes=2");
                level.setDayTime(17000);
                night=t;
            } else if (t-workSince>(crew || supply?5500:2300)) finish(server,"FAIL repair stuck "+repair.missing());
            return;
        }
        int beds=0;
        for (var u:level.getAllEntities()) if (u instanceof CitizenEntity c && c.isSleeping() && c.getSleepingPos().isPresent()) beds++;
        if (beds>=2) {finish(server,"PASS repair and sleep beds="+beds);return;}
        if (t-night>1600) finish(server,"FAIL sleep beds="+beds);
    }
    VillageSeedScenario() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,this::start);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,this::tick);
    }
    private void force(ServerLevel level,int x,int z) {
        var c=new ChunkPos(x,z);
        if (tickets.add(c)) level.setChunkForced(x,z,true);
    }
    private void finish(MinecraftServer server,String status) {
        finished=true;
        for (var c:tickets) server.overworld().setChunkForced(c.x,c.z,false);
        System.out.println("VILLAGE_RESULT seed="+server.overworld().getSeed()+" "+status);
        server.halt(false);
    }
    private void start(ServerStartedEvent event) {
        var server=event.getServer();
        var level=server.overworld();
        var spawn=level.getSharedSpawnPos();
        try {
            var service=LifeMod.service(server);
            System.out.println("VILLAGE_SPAWN seed="+level.getSeed()+" pos="+spawn.toShortString()+" active="+(service!=null && service.active()));
            if (level.getSeed()!=Long.parseLong(System.getProperty("colonyloom.seedSmoke"))) throw new IllegalStateException("wrong seed");
            if (service==null || !service.active()) throw new IllegalStateException("inactive");
            start=VillageLocator.nearest(VillageLocator.sites(service,level),spawn.getX(),spawn.getZ(),false);
            if (start==null) {finish(server,"FAIL no startup village");return;}
            id=inspect(level,start);
            for (int i=-1;i<=0;i++) for (int j=-1;j<=0;j++)
                force(level,(start.x()+1>>4)+i,(start.z()+2>>4)+j);
        } catch (Throwable failure) {
            failure.printStackTrace();
            finish(server,"FAIL "+failure);
        }
    }

    private UUID inspect(ServerLevel level,VillageLocator.Site site) {
        var required=EnumSet.of(TOWN_HALL,WAREHOUSE,BUILDER_HUT,RESIDENCE);
        UUID village=null;
        int checked=0,houses=0,markers=0;
        int y=0;
        for (int x=(site.x()-28)>>4;x<=(site.x()+28)>>4;x++) for (int z=(site.z()-14)>>4;z<=(site.z()+14)>>4;z++) {
            var chunk=level.getChunkSource().getChunkNow(x,z);
            if (chunk==null) continue;
            for (var be:new ArrayList<>(chunk.getBlockEntities().values())) {
                if (!(be instanceof ColonyBlockEntity hut)) continue;
                var kind=ColonySites.kind(hut.getBlockState());
                if (hut.colony()==null || !required.remove(kind) && kind!=RESIDENCE) continue;
                if (kind==RESIDENCE) houses++;
                markers++;
                if (village==null) village=hut.colony();
                if (!village.equals(hut.colony()) || hut.stage()!=ColonyBlockEntity.teen_pro_YT_DONE) throw new IllegalStateException("incomplete "+kind);
                int turns=ColonySites.turns(hut.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING));
                var control=kind.plan().control();
                if (!hut.getBlockPos().equals(ColonySites.world(hut.origin(),turns,control.x(),0,control.z()))) throw new IllegalStateException("marker outside "+kind);
                y=hut.origin().getY();
                for (var c:kind.plan().cells()) {
                    if (c.material()==BuildMaterial.CLEAR) continue;
                    var at=ColonySites.world(hut.origin(),turns,c.x(),c.y(),c.z());
                    var found=level.getBlockState(at).getBlock().asItem();
                    if (found!=ColonyMaterials.free(c.material()) && !found.getDefaultInstance().is(ColonyMaterials.tag(c.material())))
                        throw new IllegalStateException("wrong "+kind+" "+at+" expected "+c.material()+" got "+level.getBlockState(at));
                    checked++;
                }
            }
        }
        if (!required.isEmpty()) throw new IllegalStateException("missing "+required);
        var center=new BlockPos(site.x(),y,site.z());
        var spawn=level.getSharedSpawnPos();
        if (houses<3 || markers<6) throw new IllegalStateException("missing houses "+houses);
        System.out.println("VILLAGE_CHECK pos="+center.toShortString()+" distance="+Math.round(Math.sqrt(site.distance2(spawn.getX(),spawn.getZ())))+
                " biome="+level.getBiome(center).unwrapKey().orElseThrow().location()+" buildings="+markers+" houses="+houses+" blocks="+checked+" tick="+level.getServer().getTickCount());
        return village;
    }
    private void tick(ServerTickEvent.Post event) {
        var server=event.getServer();
        if (finished || start==null) return;
        int t=server.getTickCount();
        try {
            var level=server.overworld();
            var service=LifeMod.service(server);
            if (walking) {
                if (t>=140) routes(server,service,t);
                return;
            }
            if (production) {
                if (t>=140) runIndustry(server,service,t);
                return;
            }
            if (measuring) {
                if (measure(server,service,t)) finish(server,"PASS tps");
                else if (measured>=nanos.length || t>2100+nanos.length) finish(server,"FAIL insufficient active entities");
                return;
            }
            if (alarm && began!=0) {alarm(server,service,t);return;}
            if (observe && began!=0) {observeVillage(server,service,t);return;}
            if (repair!=null) {if (house) houseWork(server,service,t); else if (audit) auditWork(server,service,t); else checkWork(server,service,t);return;}
            if (!exploring) {
                int count=0;
                for (var entity:level.getAllEntities()) if (entity instanceof CitizenEntity u && u.isAlive()
                        && service.registry().citizens(id).stream().anyMatch(c->c.citizenId().equals(u.citizenId()))) count++;
                if (count==5) {
                    if (alarm) {
                        if (t>=120) alarm(server,service,t);
                        return;
                    }
                    if (house || audit || supply || crew || rebuild || "work".equals(System.getProperty("colonyloom.seedExplore"))) {
                        service.sites().settings(new ColonySites.Settings(2,false,false,200));
                        if (t<120) return; // Entity binding and the first life scan complete after spawning.
                    }
                    System.out.println("VILLAGE_CITIZENS live="+count+" tick="+t);
                    if (observe) {observeVillage(server,service,t);return;}
                    if (house || audit || supply || crew || rebuild || "work".equals(System.getProperty("colonyloom.seedExplore"))) {startWork(server,service);return;}
                    if (!Boolean.getBoolean("colonyloom.seedExplore")) {finish(server,"PASS");return;}
                    exploring=true;
                    since=t;
                    int x=Math.floorDiv(level.getSharedSpawnPos().getX()>>4,10)*10+53;
                    int z=Math.floorDiv(level.getSharedSpawnPos().getZ()>>4,10)*10+3;
                    for (int a=-2;a<=1;a++) for (int b=-2;b<=1;b++) force(level,x+a,z+b);
                    System.out.println("VILLAGE_EXPLORE chunk="+x+","+z);
                } else if (t>240) finish(server,"FAIL live="+count+" records="+service.registry().citizens(id).size());
            } else {
                for (var site:VillageLocator.sites(service,level)) if (!site.ruin() && site.distance2(start.x(),start.z())>350L*350) {
                    inspect(level,site);
                    finish(server,"PASS exploration");
                    return;
                }
                if (t-since==140 || t-since==280 || t-since==420) {
                    int x=Math.floorDiv(level.getSharedSpawnPos().getX()>>4,10)*10+53+(t-since)/14;
                    int z=Math.floorDiv(level.getSharedSpawnPos().getZ()>>4,10)*10+3-(t-since)/14;
                    for (int a=-2;a<=1;a++) for (int b=-2;b<=1;b++) force(level,x+a,z+b);
                    System.out.println("VILLAGE_EXPLORE chunk="+x+","+z);
                }
                if (t-since>560) finish(server,"FAIL no distant colony");
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            finish(server,"FAIL "+failure);
        }
    }
}
