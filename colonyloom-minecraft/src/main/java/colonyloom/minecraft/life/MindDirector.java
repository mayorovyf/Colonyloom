package colonyloom.minecraft.life;

import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.content.ActivityDefinition.Place;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.life.state.SkillTree;
import colonyloom.core.life.content.Skill;
import colonyloom.gameplay.life.*;
import colonyloom.gameplay.life.ai.*;
import colonyloom.gameplay.life.ai.ColonyBus.Topic;
import colonyloom.gameplay.life.ai.VillagerMind.Event;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.block.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import static colonyloom.gameplay.life.ai.Action.Facts.*;

/** One instance per server. No worker thread reads a Level, inventory or entity. */
final class MindDirector {
    private final MinecraftLifeService service;
    private final DecisionWorker worker=new DecisionWorker();
    private final Map<UUID,Long> pending=new HashMap<>();
    private final Map<LifeState,Long> discontent=new WeakHashMap<>(),strike=new WeakHashMap<>(),mentored=new WeakHashMap<>();
    private final Map<LifeState,Long> thanked=new WeakHashMap<>();
    private final Map<CitizenEntity,ResidentRoute> patrols=new WeakHashMap<>();
    private final ResidentRoute.Budget patrolBudget=new ResidentRoute.Budget();
    private final Map<UUID,BlockPos> workOutpost=new HashMap<>();
    private final Map<UUID,Long> lastHungry=new HashMap<>();
    private final Map<UUID,Integer> hungryRounds=new HashMap<>();
    private final Map<UUID,Long> coordination=new HashMap<>();
    private final Map<UUID,Integer> longTrips=new HashMap<>();
    void coordinate(LifeState s,ServerLevel level,long now) {
        UUID town=s.colonyId();
        if (s.experience().rank()==SkillTree.Rank.WORKER || coordination.getOrDefault(town,0L)>now) return;
        var current=service.sites().current(town);
        if (current==null || !level.isLoaded(current) || !(level.getBlockEntity(current) instanceof ColonyBlockEntity building)) return;
        var topic="log".equals(building.missing())?Topic.LOGS:"planks".equals(building.missing())?Topic.PLANKS:null;
        if (topic==null) return;
        bus(town).send(topic,s.citizenId(),at(level,current),now);
        coordination.put(town,now+(s.experience().rank()==SkillTree.Rank.ELDER?200:400));
    }
    void trade(UUID id) {
        var trader=service.life().state(id);
        if (trader==null || trader.deceased()) return;
        success(trader,SkillTree.TRADE,Skill.SOCIAL);
        trader.xp(Skill.SOCIAL,trader.xp(Skill.SOCIAL)+3);
        service.life().changed(id);
    }
    void defenses(ServerLevel level,Campaign.Town town,long now) {
        if (!service.sites().settings().mayor() || !Campaign.npc(service,town.colony()) || town.hall().mayor()==null
                || town.hall().enemy()!=null || !threatened(level,town.id())) return;
        var realms=Realms.of(level);
        var data=realms.state(town.id());
        if (data.getLong("nextDefense")>now) return;
        data.putLong("nextDefense",now+1200);
        realms.setDirty();
        if (data.getInt("wallHp")<=0) Siege.build(service,level,town,"wall");
        var stock=Frontier.stores(service,level,town.id());
        for (var unit:town.units()) {
            var guard=service.life().byBody(unit.citizenId());
            if (guard==null || !unit.isAlive() || guard.deceased() || unit.isSleeping() || unit.survival().active()
                    || !unit.blockPosition().closerThan(town.pos(),20)) continue;
            if (unit.inventory().getItems().stream().anyMatch(item->item.is(ItemTags.SWORDS))) {
                guard.xp(Skill.ATHLETICS,guard.xp(Skill.ATHLETICS)+2);
                service.life().changed(guard.citizenId());
            }
            var torch=net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState();
            for (var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var place=unit.blockPosition().relative(dir,2);
                if (!level.isLoaded(place) || !town.colony().territory().contains(at(level,place))
                        || !level.isEmptyBlock(place) || !torch.canSurvive(level,place)
                        || level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK,place)>4
                        || !ResidentRoute.clear(unit,place,unit.getEyePosition())) continue;
                var stack=ColonyStock.takeOne(stock,i->i.is(Items.TORCH));
                if (stack.isEmpty()) return;
                if (!level.setBlockAndUpdate(place,torch)) net.minecraft.world.level.block.Block.popResource(level,unit.blockPosition(),stack);
                else unit.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
                return;
            }
        }
    }
    void close() {worker.close();pending.clear();}
    void tick() {
        long now=service.gameTime();
        worker.drain(16,result->{
            Long token=pending.get(result.id());
            if (token==null || token!=result.sampled()) return;
            pending.remove(result.id());
            var state=service.life().state(result.id());
            if (state==null || state.deceased() || now-result.sampled()>100) return;
            var mind=mind(state);
            var messages=bus(state.colonyId());
            if (messages.revision()!=result.revision() || !(service.entity(result.id()) instanceof CitizenEntity actor)
                    || actor.isQuarantined() || !(actor.level() instanceof ServerLevel level)) return;
            var body=service.body(result.id());
            if (body==null || !body.present() || body.busy()) return;
            if (state.experience().revision()==result.experienceRevision())
                state.experience().apply(result.learned());
            mind.accept(result.situation(),result.decision(),now,result.revision());
            targets.remove(state);
            if (result.decision()==null) return;
            var scan=survey(state.colonyId(),level,now);
            switch (result.decision().step()) {
                case REQUEST -> {
                    if ("planks".equals(scan.missing()) || "log".equals(scan.missing())) {
                        messages.send("planks".equals(scan.missing())?Topic.PLANKS:Topic.LOGS,
                                state.citizenId(),body.position(),now);
                        mind.notice(Event.ASKED,now,400);
                    }
                }
                case GET_BREAD -> {
                    var p=nearest(actor,scan.food());
                    if (p!=null && body.food()<16) targets.put(state,at(level,p));
                }
                case DEFEND -> {
                    var call=messages.read(Topic.GUARD,now);
                    if (call!=null && state.citizenId().equals(call.assignee())) targets.put(state,call.position());
                }
                case RETREAT -> {
                    var safe=refuge(state,body.position());
                    if (safe!=null) targets.put(state,safe);
                }
                default -> {}
            }
        });
        if (now%100==0) pending.values().removeIf(t->now-t>120);
    }
    boolean striking(LifeState s) {return strike.getOrDefault(s,0L)>service.gameTime();}
    void strikeCheck(LifeState s,boolean missing,long now) {
        var c=service.colony(s.colonyId());
        boolean abused=c!=null && s.trust(c.ownerId())<=-40;
        if (!abused && !missing && s.mood()>=24) {discontent.remove(s);strike.remove(s);return;}
        long since=discontent.computeIfAbsent(s,key->now);
        if (!striking(s) && (now-since>(abused?320:2400))) {
            strike.put(s,now+1200);
            discontent.put(s,now+1200);
            service.speak(s.citizenId(),abused?"Я не буду работать, пока меня бьют.":"Мне нужны отдых и нормальные условия.");
        }
    }
    private final Map<LifeState,VillagerMind> minds=new WeakHashMap<>();
    private final Map<LifeState,WorldPosition> targets=new WeakHashMap<>();
    private final Map<UUID,ColonyBus> mail=new HashMap<>();
    private final Map<UUID,Survey> surveys=new HashMap<>();
    private long frame=-1;
    private int used;
    void reschedule(LifeState state) {
        pending.remove(state.citizenId());
        targets.remove(state);
        mind(state).invalidate();
    }
    private record Survey(long expires,BlockPos order,String missing,boolean repair,boolean housing,
                          List<BlockPos> food,List<BlockPos> wood,List<BlockPos> planks) {}
    MindDirector(MinecraftLifeService service) {this.service=service;}
    ColonyBus bus(UUID town) {return mail.computeIfAbsent(town,key->new ColonyBus());}
    VillagerMind mind(LifeState state) {return minds.computeIfAbsent(state,s->new VillagerMind(s.citizenId()));}
    WorldPosition objective(UUID id) {return targets.get(service.life().state(id));}
    private static WorldPosition at(ServerLevel level,BlockPos pos) {
        return new WorldPosition(level.dimension().location().toString(),pos.getX(),pos.getY(),pos.getZ());
    }
    void donation(UUID town,ServerPlayer player,int amount) {
        long now=service.gameTime();
        for (var body:player.level().getEntitiesOfClass(CitizenEntity.class,player.getBoundingBox().inflate(20,8,20))) {
            if (!body.isAlive() || body.isSleeping()) continue;
            var state=service.life().byBody(body.citizenId());
            if (state==null || state.deceased() || !town.equals(state.colonyId()) || thanked.getOrDefault(state,0L)>now) continue;
            state.rememberPlayer(player.getUUID(),Math.min(6,1+amount/8));
            thanked.put(state,now+600);
            service.life().changed(state.citizenId());
        }
        surveys.remove(town);
    }
    void routeFailed(CitizenEntity actor) {
        var state=service.life().byBody(actor.citizenId());
        if (state==null || state.deceased()) return;
        var mind=mind(state);
        if (!mind.remembers(Event.BLOCKED,service.gameTime())) {
            state.experience().setback(SkillTree.LOGISTICS);
            service.life().changed(state.citizenId());
        }
        mind.notice(Event.BLOCKED,service.gameTime(),240);
        mind.invalidate();
    }
    void attacked(UUID id,LivingEntity body,Entity attacker) {
        var state=service.life().state(id);
        if (state==null || !(body.level() instanceof ServerLevel level)) return;
        long now=service.gameTime();
        reschedule(state);
        mind(state).notice(Event.ATTACK,now,240);
        recordRisk(state,body,false,true);
        if (attacker instanceof ServerPlayer player) {
            state.rememberPlayer(player.getUUID(),-20);
            service.life().changed(id);
        }
        if (attacker instanceof Mob && attacker instanceof Enemy)
            bus(state.colonyId()).send(Topic.GUARD,id,at(level,body.blockPosition()),now);
    }
    void recordRisk(LifeState state,LivingEntity body,boolean death,boolean hostile) {
        if (state==null || !(body.level() instanceof ServerLevel level)) return;
        var citizen=state.body()==null?null:service.registry().findCitizen(state.body()).orElse(null);
        var kind=citizen==null?null:WorkerNeeds.workplace(citizen.professionId());
        boolean equipped=body.getArmorValue()>0;
        state.experience().failure(discipline(kind),!level.isDay(),equipped);
        DangerMap.mark(level,state.colonyId(),body.blockPosition(),equipped,death,hostile);
        service.life().changed(state.citizenId());
    }
    void success(LifeState worker,SkillTree discipline,Skill skill) {
        worker.experience().success(discipline);
        long now=service.gameTime();
        if (mentored.getOrDefault(worker,0L)>now || worker.level(skill)<2
                || !(service.entity(worker.citizenId()) instanceof CitizenEntity actor)) return;
        mentored.put(worker,now+600);
        for (var pupil:actor.level().getEntitiesOfClass(CitizenEntity.class,actor.getBoundingBox().inflate(6,3,6))) {
            if (actor==pupil || !pupil.isAlive() || pupil.isSleeping() || pupil.isQuarantined()) continue;
            var junior=service.life().byBody(pupil.citizenId());
            if (junior==null || junior.deceased() || !worker.colonyId().equals(junior.colonyId())
                    || junior.level(skill)+2>worker.level(skill) || !actor.hasLineOfSight(pupil)) continue;
            junior.xp(skill,junior.xp(skill)+1+worker.level(Skill.TEACHING)/5);
            junior.meet(worker.citizenId(),Relations.compatibility(service.life().content(),junior,worker)).interacted(80);
            worker.xp(Skill.TEACHING,worker.xp(Skill.TEACHING)+1);
            service.life().changed(junior.citizenId());
            break;
        }
    }

    boolean famine(UUID town) {return hungryRounds.getOrDefault(town,0)>=3 && service.gameTime()-lastHungry.getOrDefault(town,0L)<1200;}
    BlockPos remote(UUID town) {return workOutpost.get(town);}
    boolean threatened(ServerLevel level,UUID town) {
        var data=Realms.of(level).state(town);
        return data.getInt("incidents")>=3 && level.getGameTime()-data.getLong("lastIncident")<24000;
    }
    void helped(UUID client,LifeState helper) {
        var requester=service.life().state(client);
        if (requester==null || requester.deceased() || !requester.colonyId().equals(helper.colonyId())) return;
        requester.meet(helper.citizenId(),Relations.compatibility(service.life().content(),requester,helper)).interacted(200);
        requester.obligation(helper.citizenId(),1);
        helper.obligation(client,-1);
        mind(helper).notice(Event.ASSISTED,service.gameTime(),480);
        mind(requester).invalidate();
        surveys.remove(helper.colonyId());
        service.life().changed(client);
        service.life().changed(helper.citizenId());
    }
    void maintainWatch(CitizenEntity guard,LifeState state) {
        if (guard.isSleeping() || guard.isQuarantined() || !guard.survival().canRespond(guard)) return;
        long now=service.gameTime();
        var alarm=bus(state.colonyId()).read(Topic.GUARD,now);
        if (alarm==null || !state.citizenId().equals(alarm.assignee()) || now>=alarm.lease()) return;
        if (guard.getMainHandItem().is(ItemTags.SWORDS) || guard.inventory().getItems().stream().anyMatch(s->s.is(ItemTags.SWORDS)))
            guard.survival().onDuty(guard);
    }
    void defend(CitizenEntity guard,LifeState state,long tick) {
        if (tick%10!=Math.floorMod(guard.getId(),10) || guard.isSleeping() || guard.isQuarantined()
                || guard.getHealth()<guard.getMaxHealth()*.55 || guard.survival().active() || service.campaign().deployed(guard.getUUID())) return;
        long now=service.gameTime();
        var board=bus(state.colonyId());
        var call=board.read(Topic.GUARD,now);
        if (call==null || !state.citizenId().equals(call.assignee()) || call.lease()<=now) return;
        var at=new BlockPos(call.position().x(),call.position().y(),call.position().z());
        if (!guard.blockPosition().closerThan(at,9)) return;
        var blade=guard.getMainHandItem().is(ItemTags.SWORDS)?guard.getMainHandItem():
                guard.inventory().getItems().stream().filter(s->s.is(ItemTags.SWORDS)).findFirst().orElse(null);
        if (blade==null) return;
        Mob target=null;
        double best=64;
        for (var unit:guard.level().getEntitiesOfClass(Mob.class,guard.getBoundingBox().inflate(8,3,8))) {
            if (!(unit instanceof Enemy) || !unit.isAlive() || unit.distanceToSqr(guard)>=best || !guard.hasLineOfSight(unit)) continue;
            best=unit.distanceToSqr(guard);target=unit;
        }
        if (target==null) {
            if (guard.blockPosition().closerThan(at,3)) board.finish(Topic.GUARD,state.citizenId(),now);
            return;
        }
        guard.survival().onDuty(guard);
        guard.getLookControl().setLookAt(target,30,30);
        if (best>7) {
            patrols.computeIfAbsent(guard,key->new ResidentRoute())
                    .follow(guard,target.blockPosition(),2,1.05,now,patrolBudget);
            return;
        }
        guard.swing(net.minecraft.world.InteractionHand.MAIN_HAND,true);
        if (guard.getRandom().nextDouble()>=state.experience().precision(SkillTree.COMBAT)) {
            state.experience().setback(SkillTree.COMBAT);
            service.life().changed(state.citizenId());
            return;
        }
        if (target.hurt(guard.damageSources().mobAttack(guard),3+(float)(state.experience().quality(SkillTree.COMBAT)*3))) {
            WorkRole.wear(blade);
            success(state,SkillTree.COMBAT,Skill.ATHLETICS);
            state.xp(Skill.ATHLETICS,state.xp(Skill.ATHLETICS)+1);
            if (!target.isAlive() && board.finish(Topic.GUARD,state.citizenId(),now)) helped(call.sender(),state);
        }
    }

    private Survey survey(UUID id,ServerLevel level,long now) {
        var old=surveys.get(id);
        BlockPos site=service.sites().current(id);
        if (old!=null && old.expires()>now && Objects.equals(old.order(),site)) return old;
        ColonyBlockEntity building=site!=null && level.isLoaded(site) && level.getBlockEntity(site) instanceof ColonyBlockEntity b?b:null;
        var food=new ArrayList<BlockPos>();
        var wood=new ArrayList<BlockPos>();
        var planks=new ArrayList<BlockPos>();
        for (var stock:service.sites().containers(level,id)) {
            if (!(stock instanceof BlockEntity block)) continue;
            boolean bread=false,logs=false,boards=false;
            for (int i=0;i<stock.getContainerSize();i++) {
                var item=stock.getItem(i);
                if (item.isEmpty()) continue;
                bread|=item.is(Items.BREAD);
                logs|=item.is(ItemTags.LOGS);
                boards|=item.is(ItemTags.PLANKS);
                if (bread && logs && boards) break;
            }
            if (bread) food.add(block.getBlockPos());
            if (logs) wood.add(block.getBlockPos());
            if (boards) planks.add(block.getBlockPos());
        }
        var result=new Survey(now+80,site,building==null?null:building.missing(),building!=null && building.repairing(),
                building!=null && ColonySites.kind(building.getBlockState())==ColonyBlockKind.RESIDENCE,food,wood,planks);
        surveys.put(id,result);
        return result;
    }

    private BlockPos nearest(CitizenEntity body,List<BlockPos> points) {
        BlockPos best=null;
        double distance=Double.MAX_VALUE;
        for (var p:points) {
            if (service.sites().blockedStore(body,p)) continue;
            double d=body.distanceToSqr(p.getX()+.5,p.getY(),p.getZ()+.5);
            if (d<distance) {distance=d;best=p;}
        }
        return best;
    }
    private WorldPosition refuge(LifeState state,WorldPosition here) {
        WorldPosition nearest=null;
        double distance=48;
        for (var p:service.places(state.colonyId(),Place.BED)) {
            double d=LifeRules.distance(here,p);
            if (d<distance) {nearest=p;distance=d;}
        }
        return nearest;
    }
    private static double clamp(double value) {return Math.clamp(value,0,1);}

    VillagerMind.Decision think(Resident resident,Brain.Block phase) {
        var state=resident.life();
        UUID id=state.citizenId(),town=state.colonyId();
        if (state.child() || state.deceased() || !resident.present() || resident.body().busy()
                || !(service.entity(id) instanceof CitizenEntity actor) || actor.isQuarantined()
                || !(actor.level() instanceof ServerLevel level) || service.campaign().deployed(actor.getUUID())) return null;
        long now=service.gameTime();
        if (now!=frame) {frame=now;used=0;}
        var mind=mind(state);
        var bus=bus(town);
        if (mind.senses()!=null && mind.senses().phase()!=phase.name().charAt(0)) mind.invalidate();
        if (!mind.due(now,bus.revision()) || used>=8 || pending.containsKey(id)) return mind.decision();
        used++;
        var here=resident.body().position();
        var job=service.job(id);
        var kind=WorkerNeeds.workplace(resident.body().professionId());
        boolean guard=kind==ColonyBlockKind.GUARD_TOWER || kind==ColonyBlockKind.BARRACKS
                || kind==ColonyBlockKind.BARRACKS_TOWER || kind==ColonyBlockKind.GATEHOUSE;
        boolean armed=guard && (actor.getMainHandItem().is(ItemTags.SWORDS) ||
                actor.inventory().getItems().stream().anyMatch(s->s.is(ItemTags.SWORDS)));
        boolean night=!level.isDay();
        boolean rain=service.raining(here);
        boolean threat=actor.survival().active() || mind.remembers(Event.ATTACK,now);
        double health=clamp(actor.getHealth()/Math.max(1f,actor.getMaxHealth()));
        boolean dim=level.getMaxLocalRawBrightness(actor.blockPosition())<7;
        if (rain) mind.notice(Event.RAIN,now,160);
        if (night) mind.notice(Event.NIGHT,now,160);
        if (threat && !actor.isInWater() && !guard) bus.send(Topic.GUARD,id,here,now);
        var alarm=bus.read(Topic.GUARD,now);
        boolean mayDefend=alarm!=null && armed && actor.survival().canRespond(actor)
                && !HealthEngine.urgentCare(state) && !Brain.needsRest(state)
                && alarm.position().dimension().equals(here.dimension()) && LifeRules.distance(alarm.position(),here)<48;
        boolean assigned=mayDefend && bus.claim(Topic.GUARD,id,now);
        if (assigned) {
            threat=false;
            actor.survival().onDuty(actor);
        }
        if (guard && alarm!=null && !armed) mind.notice(Event.TOOL_MISSING,now,240);
        double risk=clamp((threat?.98:0)+(night?.17:0)+(dim?.21:0)+(rain?.08:0)
                +(1-health)*.56-Math.min(.25,actor.getArmorValue()*.012)-(armed?.16:0));
        var role=discipline(kind);
        risk=clamp(risk+state.experience().exposure(role,night,actor.getArmorValue()>0)
                +DangerMap.risk(level,town,actor.blockPosition(),night,actor.getArmorValue()>0));
        var scan=survey(town,level,now);
        boolean boards="planks".equals(scan.missing());
        boolean logs="log".equals(scan.missing());
        var depot=nearest(actor,boards?scan.planks():scan.wood());
        var bread=nearest(actor,scan.food());
        var available=boards?scan.planks():scan.wood();
        boolean blocked=depot==null && !available.isEmpty();
        if (blocked) mind.notice(Event.BLOCKED,now,180);
        long facts=job==null?0:JOB;
        if (bread!=null) facts|=FOOD_STORE;
        if (actor.inventory().getItems().stream().anyMatch(s->s.is(Items.BREAD))) facts|=FOOD;
        if (job!=null && kind==ColonyBlockKind.BUILDER_HUT) {
            facts|=BUILDER;
            if (boards || logs) {
                facts|=SHORTAGE;
                if (depot!=null) facts|=AVAILABLE;
                if (actor.inventory().getItems().stream().anyMatch(s->s.is(boards?ItemTags.PLANKS:ItemTags.LOGS))) facts|=MATERIAL;
            } else facts|=MATERIAL;
            if ("tool".equals(scan.missing()) || "pickaxe".equals(scan.missing())) {
                mind.notice(Event.TOOL_MISSING,now,300);
                bus.send(Topic.TOOLS,id,here,now);
            }
        }
        var order=bus.read(Topic.PLANKS,now)!=null?Topic.PLANKS:Topic.LOGS;
        var post=service.jobs().assigned(id);
        if (job!=null && post!=null && phase==Brain.Block.WORK && !HealthEngine.urgentCare(state)
                && !threat && !striking(state) && post.kind()==ColonyBlockKind.LUMBERJACK && bus.read(order,now)!=null
                && level.isLoaded(post.pos()) && level.getBlockEntity(post.pos()) instanceof ColonyBlockEntity hut
                && bus.claim(order,id,now)) {
            facts|=LOGGER;
            var bag=List.of(ColonyStock.Store.of(hut.basket()));
            if (ColonyStock.count(bag,WorkWood.teen_pro_YT_LOG)>0) facts|=LOGS;
            if (order==Topic.PLANKS) {
                facts|=ARTISAN;
                if (ColonyStock.count(bag,s->s.is(ItemTags.PLANKS))>0) facts|=PRODUCT;
                if (service.jobs().depotDoor(post)!=null && !scan.wood().isEmpty()) facts|=WOOD_STOCK;
            }
            if (actor.inventory().getItems().stream().anyMatch(s->s.is(ItemTags.AXES))
                    || actor.getMainHandItem().is(ItemTags.AXES)
                    || ColonyStock.count(service.jobs().stores(level,post.chests()),s->s.is(ItemTags.AXES))>0) facts|=AXE;
            else if ((facts&(WOOD_STOCK|LOGS|PRODUCT))==0) mind.notice(Event.TOOL_MISSING,now,300);
        }
        if (assigned) facts|=ARMED|ALARM;
        var needs=new UtilityEvaluator.Needs(1-resident.body().food()/20.0,risk,1-state.rest()/1e6,
                Math.max(1-health,Brain.needsRest(state)?1:HealthEngine.urgentCare(state)?.95:HealthEngine.needsCare(state)?.33:0),1-state.mood()/100.0,1-state.social()/1e6,1-state.recreation()/1e6);
        var colony=new UtilityEvaluator.Colony(logs || boards || bus.read(order,now)!=null?1:0,alarm==null?0:1,
                scan.housing()?1:0,scan.repair()?1:0);
        char slot=switch(phase) {case SLEEP -> 'S';case WORK -> 'W';case LEISURE -> 'L';};
        BlockPos destination=needs.hunger()>.55 && bread!=null?bread:depot;
        int distance=destination==null?0:(int)Math.sqrt(destination.distSqr(actor.blockPosition()));
        var xp=state.experience();
        var trade=discipline(kind);
        boolean missing=mind.remembers(Event.TOOL_MISSING,now) || needs.hunger()>.65;
        strikeCheck(state,missing,now);
        var situation=new UtilityEvaluator.Situation(needs,colony,facts,slot,distance,blocked && destination==null,
                xp.quality(trade),Math.clamp(.25+xp.level(trade)*.036,0,1),striking(state));
        if (worker.submit(mind,situation,now,bus.revision(),xp)) pending.put(id,now);
        if (needs.hunger()>.65 && (facts&(FOOD|FOOD_STORE))==0) {
            bus.send(Topic.FOOD,id,here,now);
            if (now-lastHungry.getOrDefault(town,-1000L)>=200) {
                int count=now-lastHungry.getOrDefault(town,-1000L)>600?1:hungryRounds.getOrDefault(town,0)+1;
                lastHungry.put(town,now);
                hungryRounds.put(town,count);
            }
        }
        if (job!=null && kind==ColonyBlockKind.BUILDER_HUT && depot!=null && distance>34 && (logs || boards)) {
            longTrips.merge(town,1,(v,one)->Math.min(12,v+1));
            if (longTrips.get(town)>=6) workOutpost.put(town,actor.blockPosition());
        }
        coordinate(state,level,now);
        DangerMap.attach(actor,level,town);
        return mind.decision();
    }
    static colonyloom.core.life.state.SkillTree discipline(ColonyBlockKind k) {
        if (k==null) return colonyloom.core.life.state.SkillTree.CRAFT;
        return switch(k) {
            case BUILDER_HUT -> colonyloom.core.life.state.SkillTree.BUILD;
            case LUMBERJACK, FARMER, QUARRY, MINER, PLANTATION -> colonyloom.core.life.state.SkillTree.HARVEST;
            case GUARD_TOWER, BARRACKS, BARRACKS_TOWER, GATEHOUSE, ARCHERY -> colonyloom.core.life.state.SkillTree.COMBAT;
            case COURIER_HUT -> colonyloom.core.life.state.SkillTree.LOGISTICS;
            default -> colonyloom.core.life.state.SkillTree.CRAFT;
        };
    }
}
