package colonyloom.minecraft.life;

import colonyloom.core.colony.Territory;
import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.content.ActivityDefinition;
import colonyloom.core.life.content.ActivityDefinition.Place;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.state.LifeState;
import colonyloom.core.life.state.Records.Activity;
import colonyloom.gameplay.life.Body;
import colonyloom.minecraft.life.entity.ResidentChildEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.random.RandomGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.levelgen.Heightmap;

final class LifeMotion {
    private final ResidentRoute.Budget searches = new ResidentRoute.Budget();
    static final int teen_pro_YT_WANDER_EVERY = 80;
    static final int teen_pro_YT_WORK_EVERY = 16;
    static final double teen_pro_YT_WORK_REACH = 2.5D;
    static final double teen_pro_YT_JOB_REACH = 1.4D;
    static final double teen_pro_YT_ARRIVAL = 1.8D;
    static final double teen_pro_YT_COMPANY = 3.0D;
    static final double teen_pro_YT_PARTNER_RANGE = 48.0D;
    static final double teen_pro_YT_SPEED = 1.0D;

    static double pace(int id,double base) {
        return base*(.96+.01*Math.floorMod(id,9));
    }
    static final int teen_pro_YT_GROUNDING = 6;
    static final int teen_pro_YT_MAX_ENGAGED = 1200;

    static final class Engaged {
        final ResidentRoute route = new ResidentRoute();
        long teen_pro_YT_nextPath;
        boolean teen_pro_YT_moving, teen_pro_YT_lying;
        WorldPosition teen_pro_YT_waypoint;
        Activity strolling, travelling;
        long walkUntil;
        UUID teen_pro_YT_look;
        int teen_pro_YT_lookTicks;
    }

    private final MinecraftLifeService teen_pro_YT_service;
    private final RandomGenerator teen_pro_YT_random;
    private final Map<UUID, Engaged> teen_pro_YT_engaged = new HashMap<>();
    private final LinkedHashSet<UUID> teen_pro_YT_pending = new LinkedHashSet<>();
    private final MotionRetry retries=new MotionRetry();

    static final class MotionRetry {
        private final java.util.LinkedHashMap<UUID,Long> wake=new java.util.LinkedHashMap<>();

        void pause(UUID id,long tick) { wake.putIfAbsent(id,tick+10); }
        void cancel(UUID id) { wake.remove(id); }
        void poll(long tick,java.util.Set<UUID> pending) {
            for (int i=0;i<32 && !wake.isEmpty();i++) {
                var first=wake.firstEntry();
                if (first.getValue()>tick) break;
                pending.add(wake.pollFirstEntry().getKey());
            }
        }
    }

    private void retry(UUID id,LifeState state,long tick) {
        if (state!=null && state.activity()!=null && !state.deceased() && teen_pro_YT_service.active())
            retries.pause(id,tick);
    }

    LifeMotion(MinecraftLifeService service, RandomGenerator random) {
        teen_pro_YT_service = Objects.requireNonNull(service);
        teen_pro_YT_random = Objects.requireNonNull(random);
    }

    void changed(UUID lifeId) { teen_pro_YT_pending.add(lifeId); }

    void look(UUID lifeId, UUID other, int ticks) {
        if (lifeId == null || other == null || lifeId.equals(other)) return;
        Engaged engaged = teen_pro_YT_engaged.get(lifeId);
        if (engaged == null) {
            if (teen_pro_YT_engaged.size() >= teen_pro_YT_MAX_ENGAGED) return;
            engaged = new Engaged();
            teen_pro_YT_engaged.put(lifeId, engaged);
        }
        engaged.teen_pro_YT_look = other;
        engaged.teen_pro_YT_lookTicks = Math.max(engaged.teen_pro_YT_lookTicks, ticks);
    }

    void hurry(UUID lifeId) {
        Engaged engaged = teen_pro_YT_engaged.get(lifeId);
        if (engaged != null) { engaged.teen_pro_YT_nextPath = 0; engaged.route.reset(); }
    }

    void forget(UUID lifeId, Entity entity) {
        retries.cancel(lifeId);
        teen_pro_YT_pending.remove(lifeId);
        Engaged engaged = teen_pro_YT_engaged.remove(lifeId);
        if (engaged != null && entity instanceof Mob mob) release(mob, engaged, false);
    }

    private record Welcome(BlockPos goal,long until, ResidentRoute route) {}
    private final Map<UUID,Welcome> welcomes=new HashMap<>();
    void welcome(UUID id,BlockPos goal,long until) { welcomes.put(id,new Welcome(goal,until,new ResidentRoute())); }

    void tick(long tick) {
        if (tick%20==0) welcomes.entrySet().removeIf(entry -> {
            Welcome w=entry.getValue();
            UUID id=entry.getKey();
            if (tick>=w.until() || !teen_pro_YT_service.active()) return true;
            if (!(teen_pro_YT_service.entity(id) instanceof Mob mob)) return false;
            Body body=teen_pro_YT_service.body(id);
            BlockPos p=w.goal();
            if (!mob.isAlive() || body==null || body.busy() || mob.blockPosition().closerThan(p,2)
                    || teen_pro_YT_service.campaign().deployed(mob.getUUID()) || !mob.level().isLoaded(p)) return true;
            if (SurvivalBrain.alert(mob)) return false;
            w.route().follow(mob,p,1.9,0.9,tick,searches);
            return false;
        });
        retries.poll(tick,teen_pro_YT_pending);
        for (UUID id : List.copyOf(teen_pro_YT_pending)) {
            retries.cancel(id);
            teen_pro_YT_pending.remove(id);
            LifeState state = teen_pro_YT_service.life().state(id);
            if (state==null || state.activity()==null || state.deceased() || teen_pro_YT_engaged.containsKey(id)) continue;
            if (teen_pro_YT_engaged.size()<teen_pro_YT_MAX_ENGAGED) teen_pro_YT_engaged.put(id,new Engaged());
            else retry(id,state,tick);
        }
        List<UUID> done = new ArrayList<>();
        for (Map.Entry<UUID, Engaged> entry : teen_pro_YT_engaged.entrySet()) {
            UUID id = entry.getKey();
            Engaged engaged = entry.getValue();
            Entity entity = teen_pro_YT_service.entity(id);
            LifeState state = teen_pro_YT_service.life().state(id);
            if (!(entity instanceof Mob mob)) { retry(id,state,tick); done.add(id); continue; }
            Body body = teen_pro_YT_service.body(id);
            if (state == null || body == null || !body.present() || state.deceased() || !teen_pro_YT_service.active()) {
                retry(id,state,tick);
                release(mob, engaged, body != null && body.busy());
                done.add(id);
                continue;
            }
            if (state.activity()!=null && state.activity().activityId().equals("colonyloom:respond_alarm")
                    && mob instanceof colonyloom.minecraft.entity.CitizenEntity guard)
                teen_pro_YT_service.minds().maintainWatch(guard,state);
            if (SurvivalBrain.alert(mob)) {
                stand(mob,engaged);
                engaged.teen_pro_YT_moving = false;
                engaged.teen_pro_YT_nextPath = 0;
                engaged.route.reset();
                continue;
            }
            if (body.busy()) {
                retry(id,state,tick);
                release(mob, engaged, true);
                done.add(id);
                continue;
            }
            if (welcomes.containsKey(id)) continue;
            if (teen_pro_YT_service.campaign().deployed(mob.getUUID())) {
                stand(mob, engaged);
                engaged.teen_pro_YT_moving = false;
                continue;
            }
            Activity activity = state.activity();
            if (engaged.teen_pro_YT_lookTicks > 0) {
                engaged.teen_pro_YT_lookTicks--;
                Entity target = engaged.teen_pro_YT_look == null ? null : teen_pro_YT_service.entity(engaged.teen_pro_YT_look);
                if (target != null && target.level() == mob.level() && target.distanceToSqr(mob) < 256.0D) mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            }
            if (activity == null) {
                release(mob, engaged, false);
                if (engaged.teen_pro_YT_lookTicks <= 0) done.add(id);
                continue;
            }
            ActivityDefinition definition = teen_pro_YT_service.life().content().activity(activity.activityId());
            if (definition == null) { release(mob, engaged, false); done.add(id); continue; }
            if (mob instanceof ResidentChildEntity child) child.managed(true);
            if (!activity.performing()) travel(id, mob, engaged, state, activity, tick);
            else perform(mob, engaged, state, activity, definition, tick);
        }
        for (UUID id : done) teen_pro_YT_engaged.remove(id);
    }

    private void travel(UUID id, Mob mob, Engaged engaged, LifeState state, Activity activity, long tick) {
        stand(mob, engaged);
        if (engaged.travelling!=activity) {
            engaged.travelling=activity;
            engaged.route.reset();
        }
        WorldPosition target = activity.target();
        double reach = activity.activityId().equals("colonyloom:collect_drops")?1.0:teen_pro_YT_ARRIVAL;
        if (activity.partner()!=null && activity.activityId().equals("colonyloom:see_doctor")) {
            var doctor=teen_pro_YT_service.life().state(activity.partner());
            if (doctor!=null && doctor.activity()!=null && id.equals(doctor.activity().partner())
                    && LifeIds.teen_pro_YT_TEND_PATIENT.equals(doctor.activity().activityId())) {
                mob.getNavigation().stop();
                engaged.teen_pro_YT_moving=false;
                teen_pro_YT_service.controller().arrived(id);
                return;
            }
        }
        if (activity.partner()!=null && activity.activityId().equals("colonyloom:conversation")) {
            Entity partner=teen_pro_YT_service.entity(activity.partner());
            if (partner!=null && partner.level()==mob.level() && mob.distanceToSqr(partner)<=9 && mob.hasLineOfSight(partner)) {
                mob.getNavigation().stop();
                engaged.teen_pro_YT_moving=false;
                teen_pro_YT_service.controller().arrived(id);
                return;
            }
            // One resident hosts the conversation. The other walks to the meeting point.
            if (distance(mob,target)<1.1) {mob.getNavigation().stop();return;}
        } else if (activity.partner() != null) {
            Entity partner = teen_pro_YT_service.entity(activity.partner());
            if (partner != null && partner.level() == mob.level() && distance(partner, target) <= teen_pro_YT_PARTNER_RANGE) {
                if (partner.distanceToSqr(mob)<=teen_pro_YT_COMPANY*teen_pro_YT_COMPANY
                        && Math.abs(mob.getY()-partner.getY())<2 && mob.hasLineOfSight(partner)) {
                    mob.getNavigation().stop();
                    mob.getLookControl().setLookAt(partner,22,18);
                    engaged.teen_pro_YT_moving=false;
                    teen_pro_YT_service.controller().arrived(id);
                    return;
                }
                target=position(partner);
                reach=1.8;
            }
        }
        BlockPos destination = new BlockPos(target.x(), target.y(), target.z());
        if (!mob.level().dimension().location().toString().equals(target.dimension())) return;
        if ((distance(mob, target) <= reach && Math.abs(mob.getY()-target.y()) < 2
                && ResidentRoute.clear(mob,destination,mob.getEyePosition())) || teen_pro_YT_service.jobs().resume(id, mob, activity.activityId())) {
            if (engaged.teen_pro_YT_moving) mob.getNavigation().stop();
            engaged.teen_pro_YT_moving = false;
            teen_pro_YT_service.controller().arrived(id);
            return;
        }
        if (engaged.route.stalled() && teen_pro_YT_service.controller().unreachable(id,activity)) {
            mob.getNavigation().stop();
            engaged.teen_pro_YT_moving=false;
            engaged.route.reset();
            return;
        }
        engaged.teen_pro_YT_moving=engaged.route.follow(mob,destination,reach,pace(mob.getId(),teen_pro_YT_SPEED),tick,searches);
    }

    private void perform(Mob mob, Engaged engaged, LifeState state, Activity activity, ActivityDefinition definition, long tick) {
        if (definition.place()==Place.BED && definition.pose()==ActivityDefinition.Pose.LIE) {
            var place=activity.target();
            var bed=new BlockPos(place.x(),place.y(),place.z());
            var level=(ServerLevel)mob.level();
            boolean same=level.dimension().location().toString().equals(place.dimension());
            if (same && mob.isSleeping() && mob.getSleepingPos().filter(bed::equals).isPresent()
                    && LifePlaces.bedReady(level,bed,true)) return;
            stand(mob,engaged);
            if (same && distance(mob,place)<=teen_pro_YT_ARRIVAL && Math.abs(mob.getY()-place.y())<2
                    && LifePlaces.bedReady(level,bed,false) && ResidentRoute.clear(mob,bed,mob.getEyePosition())) {
                mob.getNavigation().stop();
                engaged.teen_pro_YT_moving=false;
                mob.startSleeping(bed);
                if (mob.getSleepingPos().filter(bed::equals).isPresent()) {
                    engaged.teen_pro_YT_lying=true;
                    return;
                }
            }
            teen_pro_YT_service.controller().interrupt(state.citizenId());
            return;
        }
        stand(mob, engaged);
        if (definition.purpose() == ActivityDefinition.Purpose.WORK) {
            if (engaged.teen_pro_YT_moving && mob.getNavigation().isDone()) engaged.teen_pro_YT_moving = false;
            if (tick < engaged.teen_pro_YT_nextPath) return;
            engaged.teen_pro_YT_nextPath = tick + teen_pro_YT_WORK_EVERY + teen_pro_YT_random.nextInt(6);
            boolean site = LifeIds.teen_pro_YT_WORK_SITE.equals(activity.activityId());
            BlockPos near = site ? teen_pro_YT_service.sites().approach(state.colonyId(),mob) : teen_pro_YT_service.jobs().spot(state.citizenId());
            boolean exact=site && teen_pro_YT_service.sites().exactApproach(mob);
            double reach = exact?.74:site ? teen_pro_YT_WORK_REACH : teen_pro_YT_JOB_REACH;
            if (exact && near!=null && Math.hypot(near.getX()+.5-mob.getX(),near.getZ()+.5-mob.getZ())<.74) return;
            if (near != null && (near.distToCenterSqr(mob.getX(), mob.getY(), mob.getZ()) > reach * reach
                    || site && !ResidentRoute.clear(mob,near,mob.getEyePosition())))
                engaged.teen_pro_YT_moving = engaged.route.follow(mob,near,reach,pace(mob.getId(),site?1.09:1.04),tick,searches);
            return;
        }
        if ((definition.place() == Place.WANDER || definition.place() == Place.AWAY) && activity.remaining() > 200) {
            if (engaged.strolling!=activity) {
                engaged.strolling=activity;
                engaged.route.reset();
                engaged.teen_pro_YT_waypoint=null;
                engaged.teen_pro_YT_nextPath=tick+18+Math.floorMod(mob.getId(),22);
                if (engaged.teen_pro_YT_moving) mob.getNavigation().stop();
                engaged.teen_pro_YT_moving=false;
            }
            if (tick<engaged.teen_pro_YT_nextPath) return;
            WorldPosition waypoint = engaged.teen_pro_YT_waypoint;
            if (waypoint!=null && (distance(mob,waypoint)<=teen_pro_YT_ARRIVAL || engaged.route.stalled())) {
                if (engaged.teen_pro_YT_moving) mob.getNavigation().stop();
                engaged.teen_pro_YT_moving=false;
                engaged.route.reset();
                engaged.teen_pro_YT_waypoint=null;
                engaged.teen_pro_YT_nextPath=tick+15+teen_pro_YT_random.nextInt(30);
                return;
            }
            if (waypoint==null || tick>=engaged.walkUntil) {
                waypoint=teen_pro_YT_service.routes().outing(state,mob,false);
                if (waypoint==null) waypoint=wander(state,activity,definition,mob);
                engaged.teen_pro_YT_waypoint=waypoint;
                engaged.walkUntil=tick+360;
            }
            engaged.teen_pro_YT_nextPath=tick+9+Math.floorMod(mob.getId(),7);
            if (waypoint!=null)
                engaged.teen_pro_YT_moving=engaged.route.follow(mob,new BlockPos(waypoint.x(),waypoint.y(),waypoint.z()),
                        teen_pro_YT_ARRIVAL,pace(mob.getId(),.94),tick,searches);
            return;
        }
        if (engaged.teen_pro_YT_moving && mob.getNavigation().isDone()) engaged.teen_pro_YT_moving = false;
        if (activity.partner() != null && engaged.teen_pro_YT_lookTicks <= 0) {
            Entity partner = teen_pro_YT_service.entity(activity.partner());
            if (partner != null && partner.level() == mob.level() && partner.distanceToSqr(mob) < 64.0D) mob.getLookControl().setLookAt(partner, 30.0F, 30.0F);
        }
        if (activity.activityId().equals("colonyloom:respond_alarm") && mob instanceof colonyloom.minecraft.entity.CitizenEntity guard)
            teen_pro_YT_service.minds().defend(guard,state,tick);
        animate(mob, definition.animation(), tick);
    }

    private void animate(Mob mob, ActivityDefinition.Animation animation, long tick) {
        double yaw = Math.toRadians(mob.getYRot());
        double ahead = 3.0D;
        double x = mob.getX() - Math.sin(yaw) * ahead, z = mob.getZ() + Math.cos(yaw) * ahead;
        switch (animation) {
            case LOOK_UP -> mob.getLookControl().setLookAt(x, mob.getEyeY() + 5.0D, z);
            case LOOK_AROUND -> {
                if (mob.getNavigation().isDone() && (tick+mob.getId())%45==0) {
                    double gaze=yaw+(teen_pro_YT_random.nextDouble()-.5)*1.6;
                    mob.getLookControl().setLookAt(mob.getX()-Math.sin(gaze)*ahead,mob.getEyeY(),
                            mob.getZ()+Math.cos(gaze)*ahead,12f,12f);
                }
            }
            case SWING -> { if (tick % 25 == 0) mob.swing(InteractionHand.MAIN_HAND); }
            case JUMP -> { if (mob.onGround() && tick % 16 == 0) mob.getJumpControl().jump(); }
            case SPIN -> { mob.setYRot(mob.getYRot() + 15.0F); mob.yBodyRot = mob.getYRot(); mob.yHeadRot = mob.getYRot(); }
            case NOD -> mob.getLookControl().setLookAt(x, mob.getEyeY() + (tick % 20 < 10 ? -1.5D : 0.5D), z);
            case SHAKE -> mob.yHeadRot = mob.yBodyRot + (tick % 8 < 4 ? 25.0F : -25.0F);
            default -> {}
        }
    }

    private WorldPosition wander(LifeState state, Activity activity, ActivityDefinition definition, Mob mob) {
        Territory territory = teen_pro_YT_service.territory(state.colonyId());
        if (territory == null) return null;
        int radius = Math.max(2, definition.place() == Place.AWAY ? definition.radius() * 2 : definition.radius());
        WorldPosition center = activity.target();
        int x = Math.max(territory.minX(), Math.min(territory.maxX(), center.x() + teen_pro_YT_random.nextInt(2 * radius + 1) - radius));
        int z = Math.max(territory.minZ(), Math.min(territory.maxZ(), center.z() + teen_pro_YT_random.nextInt(2 * radius + 1) - radius));
        return grounded((ServerLevel) mob.level(), new WorldPosition(center.dimension(), x, center.y(), z));
    }

    private static WorldPosition grounded(ServerLevel level, WorldPosition position) {
        if (!level.isLoaded(new BlockPos(position.x(), position.y(), position.z()))) return position;
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, position.x(), position.z());
        return Math.abs(surface - position.y()) <= teen_pro_YT_GROUNDING ? new WorldPosition(position.dimension(), position.x(), surface, position.z()) : position;
    }

    private void stand(Mob mob, Engaged engaged) {
        if (engaged.teen_pro_YT_lying || mob.getPose() == Pose.SLEEPING) {
            if (mob.getSleepingPos().isPresent()) mob.stopSleeping();
            mob.setPose(Pose.STANDING);
            engaged.teen_pro_YT_lying = false;
        }
    }

    private void release(Mob mob, Engaged engaged, boolean busy) {
        if (!busy && engaged.teen_pro_YT_moving) mob.getNavigation().stop();
        engaged.teen_pro_YT_moving = false;
        engaged.teen_pro_YT_waypoint = null;
        stand(mob,engaged);
        if (mob instanceof ResidentChildEntity child) child.managed(false);
    }

    static WorldPosition position(Entity entity) {
        BlockPos pos = entity.blockPosition();
        return new WorldPosition(entity.level().dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    static double distance(Entity entity, WorldPosition target) {
        if (!entity.level().dimension().location().toString().equals(target.dimension())) return Double.MAX_VALUE;
        double dx = entity.getX() - (target.x() + 0.5D), dy = entity.getY() - target.y(), dz = entity.getZ() - (target.z() + 0.5D);
        return Math.sqrt(dx * dx + dy * dy * 0.25D + dz * dz);
    }
}
