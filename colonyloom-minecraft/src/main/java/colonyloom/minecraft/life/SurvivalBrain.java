package colonyloom.minecraft.life;

import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.entity.ResidentChildEntity;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Transient server-side reflexes. World references are never retained by a resident's memory. */
public final class SurvivalBrain {
    enum Mode { NORMAL, ESCAPE, SURFACE }
    private static final WeakHashMap<Level,ResidentRoute.Budget> LIMITS = new WeakHashMap<>();
    private Mode mode = Mode.NORMAL;
    private long dutyUntil, afraidUntil, nextPlan, blastUntil;
    private Vec3 danger;
    private BlockPos destination;
    private int turn;

    public boolean active() { return mode != Mode.NORMAL; }
    static boolean alert(Mob mob) {
        return mob instanceof CitizenEntity c && c.survival().active()
                || mob instanceof ResidentChildEntity child && child.survival().active();
    }

    boolean canRespond(Mob mob) {
        return !mob.isInWater() && mob.level().getGameTime()>=blastUntil
                && mob.getHealth()>=mob.getMaxHealth()*.55f;
    }

    public void onDuty(Mob mob) {
        if (!canRespond(mob)) return;
        dutyUntil = mob.level().getGameTime() + 25;
        if (mode == Mode.ESCAPE) {
            mob.getNavigation().stop();
            mode = Mode.NORMAL;
            destination = null;
        }
    }

    static Mode decide(boolean water, boolean onDuty, boolean threatened) {
        if (water) return Mode.SURFACE;
        return threatened && !onDuty ? Mode.ESCAPE : Mode.NORMAL;
    }

    static double exitScore(boolean water, int distance, double alignment, boolean failed) {
        return (water ? -distance + alignment : distance * (1 + alignment)) - (failed ? 30 : 0);
    }

    static double risk(double squared, boolean primed, boolean targeting) {
        return (primed ? 200 : 0) + (targeting ? 40 : 0) + 145 - squared;
    }

    private void scan(Mob mob, long now) {
        double best = 0;
        for (Mob other : mob.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(12,6,12),
                m -> m != mob && m.isAlive() && (m instanceof Enemy || m.getTarget() == mob))) {
            boolean targeting = other.getTarget() == mob;
            if (other instanceof NeutralMob && !targeting && other.getTarget() == null) continue;
            double distance = other.distanceToSqr(mob);
            if (distance > 144 || (!targeting && !mob.hasLineOfSight(other))) continue;
            boolean primed=other instanceof Creeper c && c.getSwellDir()>0;
            if (primed) blastUntil=now+50;
            double score = risk(distance, primed, targeting);
            if (score <= best) continue;
            best = score;
            if (danger == null || danger.distanceToSqr(other.position()) > 9) nextPlan = now;
            danger = other.position();
            afraidUntil = now + 60;
        }
    }

    public void tick(Mob mob) {
        if (mob.isPassenger() || mob.isNoAi()) return;
        long now = mob.level().getGameTime();
        boolean water = mob.isInWater();
        if ((mob.tickCount + mob.getId()) % 10 == 0 || mob.hurtTime == 9) scan(mob,now);
        boolean duty = now < dutyUntil && canRespond(mob);
        if (now >= afraidUntil) danger = null;
        Mode desired = decide(water,duty,danger != null);
        if (desired != mode) {
            mob.getNavigation().stop();
            destination = null;
            nextPlan = now;
            mode = desired;
            turn = 0;
        }
        if (!active()) return;
        if (mob.isSleeping()) mob.stopSleeping();
        if (water) {
            mob.getJumpControl().jump();
            if (mob.isEyeInFluid(FluidTags.WATER) && mob.getDeltaMovement().y < 0.06)
                mob.setDeltaMovement(mob.getDeltaMovement().add(0,0.045,0));
        }
        if (water && mob.isEyeInFluid(FluidTags.WATER)) return;
        if (now < nextPlan) return;
        if (!LIMITS.computeIfAbsent(mob.level(), k -> new ResidentRoute.Budget()).take(now)) return;
        nextPlan = now + (water ? 10 : 16);
        Vec3 pos = mob.position();
        Vec3 away = danger == null ? Vec3.ZERO : pos.subtract(danger).multiply(1,0,1).normalize();
        double best = -Double.MAX_VALUE;
        BlockPos chosen = null;
        int range = water ? 12 : 9;
        // Test a rotating fan, including the flanks when a wall blocks the direct exit.
        for (int i=0; i<12; i++) {
            double angle = (i + (turn % 3) / 3.0) * Math.PI / 6;
            double dx = Math.cos(angle), dz = Math.sin(angle);
            double dot = dx*away.x + dz*away.z;
            if (!water && dot < -0.01) continue;
            for (int r = water ? 1 : range; water ? r <= range : r >= 3; r += water ? 1 : -3) {
                BlockPos at = BlockPos.containing(pos.x+dx*r, pos.y, pos.z+dz*r);
                if (!mob.level().isLoaded(at)) break;
                if (water && mob.level().getFluidState(at).is(FluidTags.WATER)) continue;
                BlockPos p = landing(mob,at);
                if (p == null) continue;
                double score = exitScore(water, r, dot, p.equals(destination) && mob.getNavigation().isDone());
                if (score > best) { best = score; chosen = p; }
                break;
            }
        }
        turn++;
        destination = chosen;
        if (chosen == null) {
            // In open water keep swimming on a stable heading until the shore enters range.
            if (water) {
                double heading = (mob.getId() + turn / 12) * 2.399963;
                double x = pos.x + Math.cos(heading) * 4, z = pos.z + Math.sin(heading) * 4;
                BlockPos ahead = BlockPos.containing(x,pos.y,z);
                if (mob.level().isLoaded(ahead) && mob.level().getFluidState(ahead).is(FluidTags.WATER)
                        && mob.level().getBlockState(ahead.above()).isAir()) {
                    mob.getNavigation().moveTo(x,pos.y,z,1.1);
                }
            }
            return;
        }
        var path = mob.getNavigation().createPath(chosen,0);
        if (path == null || path.getNodeCount() < 2) return;
        if (!water) {
            if (!ResidentRoute.dry(mob,path)) return;
            for (int i=1; i<path.getNodeCount(); i++) {
                BlockPos p = path.getNodePos(i);
                if (Vec3.atBottomCenterOf(p).distanceToSqr(danger) < Math.min(9, pos.distanceToSqr(danger))) return;
            }
        }
        mob.getNavigation().moveTo(path,water ? 1.15 : 1.35);
    }

    private static BlockPos landing(Mob mob, BlockPos center) {
        if (ResidentRoute.safe(mob,center)) return center;
        if (ResidentRoute.safe(mob,center.above())) return center.above();
        return ResidentRoute.safe(mob,center.below()) ? center.below() : null;
    }
}
