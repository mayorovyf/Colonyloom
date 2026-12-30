package colonyloom.minecraft.life;

import colonyloom.core.citizen.CitizenRecord;
import colonyloom.core.colony.ColonyRuntime;
import colonyloom.core.life.RichText;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.block.ColonyBlockEntity;
import colonyloom.minecraft.life.block.ColonyBlocks;
import colonyloom.minecraft.life.net.LifePayloads.Choice;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.levelgen.Heightmap;
import static colonyloom.minecraft.life.block.ColonyBlockKind.*;

public final class Campaign {
    record Town(ColonyRuntime colony, ColonyBlockEntity hall, List<CitizenEntity> units, int fort, UUID realm) {
        UUID id() { return colony.colonyId(); }
        BlockPos pos() { return hall.getBlockPos(); }
        boolean near(Town other) { return pos().distSqr(other.pos()) <= WarRules.RANGE * WarRules.RANGE; }
        boolean ready(long time) { return hall.enemy()==null && hall.safeUntil()<=time; }
    }
    private record Order(String mode, UUID leader, BlockPos point, UUID owner) {}
    private final Map<UUID,Order> orders = new HashMap<>();
    private final Set<UUID> deployed = new HashSet<>();
    private final Map<UUID,UUID> returning = new HashMap<>();
    boolean deployed(UUID body) { return deployed.contains(body); }

    static boolean npc(MinecraftLifeService s, ColonyRuntime c) {
        return WarRules.independent(c) || s.colony(c.ownerId())!=null;
    }

    static Map<UUID,Town> towns(MinecraftLifeService s, ServerLevel level) {
        Map<UUID,ColonyBlockEntity> halls = new TreeMap<>();
        Map<UUID,Integer> forts = new HashMap<>();
        for (var h:ColonyBlocks.loaded(level)) {
            if (h.colony()==null || !level.isPositionEntityTicking(h.getBlockPos())) continue;
            var kind=ColonySites.kind(h.getBlockState());
            if (kind==TOWN_HALL) halls.merge(h.colony(),h,(a,b) -> a.getBlockPos().asLong()<b.getBlockPos().asLong()?a:b);
            if ((kind==GUARD_TOWER || kind==BARRACKS || kind==BARRACKS_TOWER) && h.stage()==ColonyBlockEntity.teen_pro_YT_DONE)
                forts.merge(h.colony(),h.tier(),Math::max);
        }
        Map<UUID,Town> result=new LinkedHashMap<>();
        for (var hall:halls.values()) {
            var c=ColonyFounding.find(s.registry(),hall.colony());
            if (c==null || !c.available() || !level.dimension().location().toString().equals(c.territory().dimension())) continue;
            List<CitizenEntity> units=new ArrayList<>();
            for (var r:s.registry().citizens(c.colonyId())) {
                if (r.lifecycle()!=CitizenRecord.Lifecycle.ALIVE || !(GUARD_TOWER.profession().equals(r.professionId())
                        || BARRACKS.profession().equals(r.professionId()) || ARCHERY.profession().equals(r.professionId())
                        || GATEHOUSE.profession().equals(r.professionId()) || COMBAT_ACADEMY.profession().equals(r.professionId()))) continue;
                var state=s.life().byBody(r.citizenId());
                if (state==null || state.deceased() || state.child()) continue;
                var body=s.body(state.citizenId());
                if (body==null || body.busy() || !body.present()) continue;
                if (s.entity(state.citizenId()) instanceof CitizenEntity unit && unit.isAlive() && !unit.isQuarantined()
                        && unit.level()==level && level.isPositionEntityTicking(unit.blockPosition())) units.add(unit);
                if (units.size()==16+2*Science.rank(level,c.colonyId(),Science.FOOT,2)) break;
            }
            var parent=ColonyFounding.find(s.registry(),c.ownerId());
            UUID realm=parent==null?c.ownerId():parent.ownerId();
            result.put(c.colonyId(),new Town(c,hall,units,forts.getOrDefault(c.colonyId(),0),realm));
        }
        return result;
    }

    private static boolean eligible(Town a,Town b,long now) {
        return a!=b && a.near(b) && !Realms.of((ServerLevel)a.hall().getLevel()).protectedPair(a,b) && a.ready(now) && b.ready(now) && !a.units().isEmpty() && WarRules.canFight(a.colony(),b.colony(),
                a.pos().distSqr(b.pos()),now,a.hall().safeUntil(),b.hall().safeUntil());
    }

    private static String key(String text) { return RichText.key("war."+text); }

    void panel(MinecraftLifeService s, ServerLevel level, ColonyBlockEntity hall, boolean manager, List<Line> lines,List<Choice> choices) {
        var map=towns(s,level);
        var a=map.get(hall.colony());
        if (a==null || a.hall()!=hall) { lines.add(new Line(key("main"),"",-1)); return; }
        long now=level.getGameTime();
        lines.add(new Line(key("units"),Integer.toString(a.units().size()),-1));
        lines.add(new Line(key("goal"),"",-1));
        if (hall.enemy()!=null) {
            var b=map.get(hall.enemy());
            lines.add(new Line(key(hall.attacking()?"attack":"defend"), b==null?key("away"):RichText.literal(b.colony().name()),-1));
            int needed=30-2*Realms.tech(hall.attacking() || b==null?a:b,Science.SIEGE,4);
            lines.add(new Line(key("capture"),hall.occupation()+" / "+needed,Math.min(100,hall.occupation()*100/needed)));
            lines.add(new Line(key("seconds"),Long.toString(Math.max(0,hall.deadline()-now)/20),-1));
            choices.add(new Choice("war:withdraw",key(hall.attacking()?"withdraw":"truce"),manager));
        } else {
            if (hall.safeUntil()>now) lines.add(new Line(key("peace"),Long.toString((hall.safeUntil()-now)/20),-1));
            for (var b:map.values()) {
                if (!a.near(b) || a.realm().equals(b.realm())) continue;
                if (choices.size()>=24) break;
                String label=b.colony().name()+" · "+(int)Math.sqrt(a.pos().distSqr(b.pos()))+" м · ⚔ "+b.units().size();
                choices.add(new Choice("war:attack:"+b.id(),RichText.of("war.march",RichText.literal(label)),manager && eligible(a,b,now)));
            }
            if (choices.isEmpty()) lines.add(new Line(key("none"),"",-1));
        }
        choices.add(new Choice("war:defend",key("defend"),manager));
        choices.add(new Choice("war:release",key("release"),manager));
        var order=orders.get(a.id());
        if (order!=null) lines.add(new Line(key("order"),key(order.mode()),-1));
    }

    String order(MinecraftLifeService s,ServerLevel level,ColonyBlockEntity hall,ServerPlayer player,String action) {
        var map=towns(s,level);
        var a=map.get(hall.colony());
        long now=level.getGameTime();
        if (a==null || a.hall()!=hall || !ColonyBuildings.manager(player,a.colony())) return key("invalid");
        if (action.equals("war:withdraw") && hall.enemy()!=null) {
            var b=map.get(hall.enemy());
            if (!hall.attacking() && b!=null && !npc(s,b.colony())) return key("refuse");
            end(a,b,now);
            return key("truce");
        }
        if (action.equals("war:defend") || action.equals("war:release")) {
            if (action.equals("war:defend")) orders.put(a.id(),new Order("defend",player.getUUID(),a.pos(),a.colony().ownerId()));
            else {
                orders.remove(a.id());
                for (var unit:a.units()) if (unit.getVehicle() instanceof net.minecraft.world.entity.animal.horse.Horse) unit.stopRiding();
            }
            return key(action.substring(4));
        }
        if (Realms.of(level).vassal(a) || !action.startsWith("war:attack:")) return key("invalid");
        UUID target;
        try { target=UUID.fromString(action.substring(11)); } catch (IllegalArgumentException ex) { return key("invalid"); }
        Town b=map.get(target);
        if (b==null || !eligible(a,b,now)) return key("invalid");
        start(level,a,b,now);
        return key("attack");
    }

    public Component field(MinecraftLifeService s,ServerPlayer player,String mode) {
        if (!s.active()) return Component.translatable("war.invalid");
        var level=player.serverLevel();
        var map=towns(s,level);
        var a=map.values().stream().filter(t -> t.colony().rank(player.getUUID())!=null && ColonyBuildings.manager(player,t.colony()) && !t.units().isEmpty())
                .filter(t -> t.units().stream().anyMatch(u -> u.distanceToSqr(player)<=64*64))
                .min(Comparator.comparingDouble(t -> t.units().stream().mapToDouble(u -> u.distanceToSqr(player)).min().orElseThrow())).orElse(null);
        if (a==null || ("advance".equals(mode) && a.hall().enemy()==null)) return Component.translatable("war.invalid");
        if ("retreat".equals(mode)) {
            if (a.hall().attacking()) end(a,map.get(a.hall().enemy()),level.getGameTime());
            orders.put(a.id(),new Order("defend",player.getUUID(),a.pos(),a.colony().ownerId()));
        } else orders.put(a.id(),new Order(mode,player.getUUID(),player.blockPosition(),a.colony().ownerId()));
        return Component.literal(a.colony().name()+" · ").append(Component.translatable("war."+mode));
    }

    private void start(ServerLevel level,Town a,Town b,long now) {
        Realms.of(level).declare(a,b);
        a.hall().campaign(b.id(),a.colony().ownerId(),true,now+WarRules.TIMEOUT);
        b.hall().campaign(a.id(),b.colony().ownerId(),false,now+WarRules.TIMEOUT);
        orders.remove(a.id());
        notify(level,a,b,"war.started");
    }

    private static void notify(ServerLevel level,Town a,Town b,String key) {
        for (var p:level.players()) if (a.colony().rank(p.getUUID())!=null || b.colony().rank(p.getUUID())!=null
                || p.blockPosition().closerThan(a.pos(),96) || p.blockPosition().closerThan(b.pos(),96))
            p.sendSystemMessage(Component.translatable(key,a.colony().name(),b.colony().name()));
    }

    private void end(Town a,Town b,long now) {
        standDown(a,now);
        if (b!=null && a.id().equals(b.hall().enemy())) standDown(b,now);
    }

    private void standDown(Town a,long now) {
        a.hall().peace(now+WarRules.TRUCE);
        orders.remove(a.id());
        for (var unit:a.units()) {
            if (unit.getVehicle() instanceof net.minecraft.world.entity.animal.horse.Horse) unit.stopRiding();
            returning.put(unit.getUUID(),a.id());
        }
    }

    void tick(MinecraftLifeService s) {
        deployed.clear();
        if (returning.size()>4096) returning.clear();
        for (var level:s.server().getAllLevels()) {
            var map=towns(s,level);
            long now=level.getGameTime();
            Realms.of(level).tick(s,level,map);
            for (var a:map.values()) {
                var h=a.hall();
                if (h.enemy()==null) continue;
                var b=map.get(h.enemy());
                if (now>=h.deadline() || !a.colony().ownerId().equals(h.warOwner())) { end(a,b,now); continue; }
                if (b==null) { if (h.occupation()!=0) h.occupation(0); continue; }
                if (!a.id().equals(b.hall().enemy()) || h.attacking()==b.hall().attacking()
                        || !b.colony().ownerId().equals(b.hall().warOwner()) || !a.near(b)) { end(a,b,now); continue; }
                if (!h.attacking()) continue;
                fight(s,level,a,b,now,map);
            }
            for (var a:map.values()) {
                if (a.hall().enemy()!=null) continue;
                if (!a.units().isEmpty() && deployed.contains(a.units().getFirst().getUUID())) continue;
                if (orders.containsKey(a.id())) manoeuvre(level,a,null);
                for (var unit:a.units()) {
                    if (!a.id().equals(returning.get(unit.getUUID()))) continue;
                    if (orders.containsKey(a.id()) || unit.blockPosition().closerThan(a.pos(),7)) returning.remove(unit.getUUID());
                    else {
                        deployed.add(unit.getUUID());
                        unit.survival().onDuty(unit);
                        if (!unit.isInWater()) march(level,unit,a.pos(),1.05);
                    }
                }
                if (Realms.of(level).vassal(a) || !a.realm().equals(a.colony().ownerId()) || !npc(s,a.colony()) || !a.ready(now) || a.hall().mayor()==null || !s.sites().settings().mayor()
                        || now%1200>=20 || level.getDayTime()%24000<12000 || level.getDayTime()%24000>=22000) continue;
                map.values().stream().filter(b -> eligible(a,b,now) && b.units().size()<=a.units().size()+1)
                        .filter(b -> npc(s,b.colony()) || level.players().stream().anyMatch(p -> b.colony().rank(p.getUUID())!=null))
                        .min(Comparator.comparingDouble(b -> a.pos().distSqr(b.pos()))).ifPresent(b -> start(level,a,b,now));
            }
        }
    }

    Realms.Panel strategy(MinecraftLifeService s,ServerLevel level,ColonyBlockEntity hall,ServerPlayer player,String[] args) {
        var map=towns(s,level);
        var town=map.get(hall.colony());
        if (town==null || town.hall()!=hall || args.length<3) return null;
        UUID id;
        try { id=UUID.fromString(args[2]); } catch (IllegalArgumentException ex) { return null; }
        Town selected=map.getOrDefault(id,town);
        if (!town.near(selected)) return null;
        var realms=Realms.of(level);
        String notice="";
        if (!args[1].equals("view") && selected.id().equals(id) && player!=null && ColonyBuildings.manager(player,town.colony())) {
            if (args[1].equals("attack")) notice=order(s,level,hall,player,"war:attack:"+id);
            else if (args[1].equals("move") && args.length==4) {
                try {
                    var target=BlockPos.of(Long.parseLong(args[3]));
                    if (target.closerThan(town.pos(),320) && level.isPositionEntityTicking(target) && level.getWorldBorder().isWithinBounds(target)) {
                        var ground=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,target);
                        orders.put(town.id(),new Order("hold",player.getUUID(),ground,town.colony().ownerId()));
                        notice=key("hold");
                    } else notice=key("invalid");
                } catch (NumberFormatException invalid) { notice=key("invalid"); }
            } else notice=realms.action(s,level,town,selected,args[1],player);
        }
        return realms.panel(level,map,town,selected,notice);
    }

    private void fight(MinecraftLifeService s, ServerLevel level, Town a,Town b,long now,Map<UUID,Town> map) {
        if (npc(s,a.colony()) && Siege.closed(level,b) && now%200<20) {
            var stock=Realms.of(level).state(a);
            if (stock.getInt("ram")==0) Siege.build(s,level,a,"ram");
            if (stock.getInt("catapult")==0) Siege.build(s,level,a,"catapult");
        }
        if (a.units().isEmpty() || (npc(s,a.colony()) && !npc(s,b.colony())
                && level.players().stream().noneMatch(p -> b.colony().rank(p.getUUID())!=null))) { end(a,b,now); return; }
        var allies=new ArrayList<Town>();
        var units=new ArrayList<>(b.units());
        for (Town friend:map.values()) {
            if (friend==a || friend==b || friend.hall().enemy()!=null || friend.units().isEmpty()
                    || orders.containsKey(friend.id()) || !friend.near(b) || !Realms.of(level).supports(friend,b)
                    || Realms.of(level).protectedPair(friend,a) || deployed.contains(friend.units().getFirst().getUUID())) continue;
            allies.add(friend); units.addAll(friend.units());
            if (allies.size()==2) break;
        }
        Town defense=new Town(b.colony(),b.hall(),units,b.fort(),b.realm());
        manoeuvre(level,a,defense);
        manoeuvre(level,b,a);
        for (var friend:allies) {
            orders.put(friend.id(),new Order("aid",friend.colony().ownerId(),b.pos(),friend.colony().ownerId()));
            manoeuvre(level,friend,a);
            orders.remove(friend.id());
            for (var u:friend.units()) returning.put(u.getUUID(),friend.id());
        }
        boolean breached=Siege.assault(s,level,a,b);
        boolean present=breached && a.units().stream().anyMatch(u -> u.isAlive() && u.blockPosition().closerThan(b.pos(),7));
        boolean contested=defense.units().stream().anyMatch(u -> u.isAlive() && u.blockPosition().closerThan(b.pos(),10));
        int score=WarRules.progress(Math.min(a.hall().occupation(),b.hall().occupation()),present,contested);
        if (score!=a.hall().occupation() || score!=b.hall().occupation()) {
            a.hall().occupation(score);
            b.hall().occupation(score);
        }
        if (score<WarRules.HOLD-2*Realms.tech(a,Science.SIEGE,4)) return;
        var registry=s.registry();
        var attacker=registry.colony(a.id());
        var defender=registry.colony(b.id());
        if (!attacker.equals(a.colony()) || !defender.equals(b.colony()) || !eligibleOwners(attacker,defender)
                || a.hall().isRemoved() || b.hall().isRemoved()) { end(a,b,now); return; }
        UUID owner=WarRules.conquestOwner(attacker,npc(s,attacker));
        if (owner.equals(b.id()) || a.realm().equals(b.realm())) { end(a,b,now); return; }
        var changed=WarRules.captured(defender,owner);
        registry.beforeMutation();
        registry.updateColony(changed);
        Realms.of(level).conquer(a,b);
        end(a,b,now);
        notify(level,a,b,"war.won");
    }

    private static boolean eligibleOwners(ColonyRuntime a,ColonyRuntime b) {
        return a.available() && b.available() && !a.ownerId().equals(b.ownerId());
    }

    private void manoeuvre(ServerLevel level,Town own,Town enemy) {
        Order order=orders.get(own.id());
        if (order!=null && !order.owner().equals(own.colony().ownerId())) { orders.remove(own.id()); order=null; }
        BlockPos goal=enemy!=null && own.hall().attacking()?enemy.pos():own.pos();
        boolean hold=false;
        if (order!=null) {
            switch (order.mode()) {
                case "aid" -> goal=order.point();
                case "hold" -> { goal=order.point(); hold=true; }
                case "defend" -> goal=own.pos();
                case "advance" -> { if (enemy!=null) goal=enemy.pos(); }
                case "follow" -> {
                    var p=level.getPlayerByUUID(order.leader());
                    if (p instanceof ServerPlayer player && ColonyBuildings.manager(player,own.colony()) && player.blockPosition().closerThan(own.pos(),384))
                        goal=player.blockPosition();
                    else { orders.remove(own.id()); goal=own.pos(); }
                }
            }
        }
        var realms=Realms.of(level);
        boolean siege=enemy!=null && own.hall().attacking() && (order==null || order.mode().equals("advance")) && Siege.closed(level,enemy);
        if (siege) goal=Siege.approach(level,enemy);
        int index=0;
        var leader=realms.leader(own);
        int formation=realms.formation(own);
        var book=Science.of(level).book(own.id());
        int reach=18+2*book.rank(Science.FOOT,4);
        int bowRange=24+2*book.rank(Science.BOW,0);
        int command=12+2*book.rank(Science.FOOT,3);
        int engageRange = hold?9:reach*reach;
        for (var unit:own.units()) {
            if (!unit.isAlive()) continue;
            deployed.add(unit.getUUID());
            unit.survival().onDuty(unit);
            if (unit.isInWater()) continue;
            int slot=index++;
            String role=realms.role(unit);
            boolean bow="archer".equals(role);
            int radius=bow?bowRange*bowRange:engageRange;
            CitizenEntity target=enemy==null?null:enemy.units().stream().filter(CitizenEntity::isAlive)
                    .filter(u -> u.distanceToSqr(unit)<radius).min(Comparator.comparingDouble(u -> u.distanceToSqr(unit))).orElse(null);
            var mount=Tactics.mount(level,unit,own,role);
            if (target!=null && bow && unit.hasLineOfSight(target)) {
                mount.getNavigation().stop();
                Tactics.shoot(level,unit,target,own.hall().knowledge(),book);
            } else if (target!=null && unit.distanceToSqr(target)<=("spear".equals(role)?15:7) && unit.hasLineOfSight(target)) {
                mount.getNavigation().stop();
                unit.getLookControl().setLookAt(target,40,40);
                unit.swing(InteractionHand.MAIN_HAND);
                float damage=3+(own.hall().knowledge()>=2?1:0)+(unit.blockPosition().closerThan(own.pos(),14)?own.fort()*0.5f+0.3f*book.rank(Science.SIEGE,3):0);
                damage+=Tactics.bonus(role,mount!=unit,target.isPassenger(),leader!=null && leader.isAlive() && leader.distanceToSqr(unit)<command*command);
                if (role.equals("sword")) damage+=0.4f*book.rank(Science.FOOT,0);
                if (role.equals("spear") && target.isPassenger()) damage+=0.6f*book.rank(Science.FOOT,1);
                if (role.equals("knight")) damage+=mount!=unit?0.5f*book.rank(Science.HORSE,0):0.4f*book.rank(Science.HORSE,3);
                var victim=realms.unitColony(target);
                if (victim!=null) damage-=0.2f*Science.rank(level,victim,Science.MEDICINE,4);
                target.hurt(unit.damageSources().mobAttack(unit),damage);
            } else if (target!=null && !hold && !siege) {
                mount.getNavigation().moveTo(target,mount==unit?1.15:1.55+0.08*book.rank(Science.HORSE,1));
            } else march(level,mount,Tactics.position(goal,slot,formation,own.pos(),own.units().size()),1.05+0.05*book.rank(Science.HORSE,4));
        }
    }

    private static void march(ServerLevel level,net.minecraft.world.entity.Mob unit,BlockPos goal,double speed) {
        var from=unit.blockPosition();
        if (from.closerThan(goal,2)) { unit.getNavigation().stop(); return; }
        double x=goal.getX()-from.getX(), z=goal.getZ()-from.getZ();
        double fraction=Math.min(1,14/Math.max(1,Math.hypot(x,z)));
        var next=from.offset((int)Math.round(x*fraction),0,(int)Math.round(z*fraction));
        if (!level.isPositionEntityTicking(next)) { unit.getNavigation().stop(); return; }
        var point=fraction==1?goal:level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,next);
        var feet=ColonyJobs.footing(level,point);
        if (feet!=null) unit.getNavigation().moveTo(feet.getX()+0.5,feet.getY(),feet.getZ()+0.5,speed);
    }
}

