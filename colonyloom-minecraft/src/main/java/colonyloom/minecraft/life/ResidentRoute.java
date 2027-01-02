package colonyloom.minecraft.life;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Transient state owned by one civilian activity. Never controls a logistics or army path. */
final class ResidentRoute {
    static final class Budget {
        private long frame = Long.MIN_VALUE;
        private int used;
        private record Key(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
                           BlockPos from,BlockPos to,double reach) {}
        private record Route(long until,BlockPos[] steps) {}
        private final LinkedHashMap<Key,Route> routes=new LinkedHashMap<>();

        Path find(Mob actor,BlockPos goal,double reach,Set<BlockPos> ends,long tick,boolean retry) {
            var key=new Key(actor.level().dimension(),actor.blockPosition().immutable(),goal.immutable(),reach);
            var prior=routes.remove(key);
            if (!retry && prior!=null && prior.until()>tick && ends.contains(prior.steps()[prior.steps().length-1])) {
                var nodes=new ArrayList<Node>(prior.steps().length);
                for (var p:prior.steps()) {
                    if (!safe(actor,p)) break;
                    var node=new Node(p.getX(),p.getY(),p.getZ());
                    node.type=PathType.WALKABLE;
                    nodes.add(node);
                }
                if (nodes.size()==prior.steps().length) {
                    routes.put(key,prior);
                    return new Path(nodes,prior.steps()[nodes.size()-1],true);
                }
            }
            Path result=actor.getNavigation().createPath(ends,0);
            if (retry || result==null || !result.canReach() || result.getNodeCount()<2 || result.getNodeCount()>24)
                return result;
            var steps=new BlockPos[result.getNodeCount()];
            for (int i=0;i<steps.length;i++) {
                steps[i]=result.getNodePos(i).immutable();
                // Reuse only level, cardinal walking segments. Doors and diagonals need a new collision search.
                if (result.getNode(i).type!=PathType.WALKABLE || steps[i].getY()!=key.from().getY()
                        || i>0 && steps[i].distManhattan(steps[i-1])!=1) return result;
            }
            if (!steps[0].equals(key.from()) || !ends.contains(steps[steps.length-1])) return result;
            if (routes.size()>=128) routes.pollFirstEntry();
            routes.put(key,new Route(tick+300,steps));
            return result;
        }
        boolean take(long tick) {
            if (tick != frame) { frame = tick; used = 0; }
            if (used >= 8) return false;
            used++;
            return true;
        }
    }

    private BlockPos goal;
    private Vec3 anchor;
    private long since, retry;
    private int failures;
    private double bestDistance;
    private long closerAt,plannedAt;
    private boolean looping;
    private boolean detour;

    void reset() {
        goal=null;
        failures=0;
        looping=false;
        detour=false;
    }

    boolean check(BlockPos target, Vec3 position, long tick, boolean moving) {
        if (goal == null || !goal.equals(target)) {
            goal = target.immutable();
            anchor = position;
            since=retry=closerAt=tick;
            bestDistance=position.distanceTo(Vec3.atBottomCenterOf(target));
            looping=false;
            failures = 0;
            detour = false;
            return true;
        }
        double distance=position.distanceTo(Vec3.atBottomCenterOf(goal));
        if (distance+.8<bestDistance) {
            bestDistance=distance;
            closerAt=tick;
            looping=false;
        }
        if (tick-closerAt>=140) looping=true;
        if (anchor.distanceToSqr(position) >= 0.25) {
            anchor = position;
            since = tick;
            if (!detour) failures = 0;
        }
        if (tick < retry) return false;
        if (moving && tick-since<40) return false;
        if (!moving && tick-since>=40) {
            since=tick;
            failures=Math.min(8,failures+1);
        }
        if (moving) failures = failures >= 8 ? 7 : failures + 1;
        return true;
    }

    void reject(long tick) {
        failures = failures >= 8 ? 7 : failures + 1;
        retry = tick + Math.min(80, 5 << Math.min(failures, 4));
    }

    boolean stalled() {return looping || failures>=4;}

    boolean trySide() { return !detour && failures % 2 == 1; }

    static boolean usable(boolean reached, double startSquared, double endSquared, boolean side) {
        return reached || (!side && endSquared + 1 < startSquared);
    }

    static boolean clear(Mob mob, BlockPos target, Vec3 from) {
        if (!mob.level().isLoaded(target)) return false;
        HitResult hit = mob.level().clip(new ClipContext(from, Vec3.atCenterOf(target),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.MISS ||
                (hit instanceof net.minecraft.world.phys.BlockHitResult block && block.getBlockPos().equals(target));
    }

    static boolean safe(Mob mob, BlockPos p) {
        var world = mob.level();
        if (!world.isLoaded(p) || !world.getWorldBorder().isWithinBounds(p)) return false;
        var floor = world.getBlockState(p.below());
        var feet = world.getBlockState(p);
        return (floor.isFaceSturdy(world, p.below(), Direction.UP) || floor.is(Blocks.DIRT_PATH) || floor.is(Blocks.FARMLAND))
                && !colonyloom.minecraft.entity.ResidentNavigation.furniture(floor)
                && !floor.is(Blocks.MAGMA_BLOCK)
                && !floor.is(Blocks.CAMPFIRE) && !floor.is(Blocks.SOUL_CAMPFIRE)
                && feet.getFluidState().isEmpty() && !feet.is(Blocks.FIRE) && !feet.is(Blocks.SOUL_FIRE)
                && !feet.is(Blocks.POWDER_SNOW) && !feet.is(Blocks.SWEET_BERRY_BUSH)
                && world.noCollision(mob, mob.getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(mob.position())));
    }

    static boolean dry(Mob mob, Path path) {
        for (int i=1; i<path.getNodeCount(); i++) {
            BlockPos p = path.getNodePos(i);
            if (!mob.level().isLoaded(p) || !mob.level().getFluidState(p).isEmpty()
                    || !mob.level().getFluidState(p.below()).isEmpty()) return false;
        }
        return true;
    }

    boolean follow(Mob mob, BlockPos target, double reach, double speed, long tick, Budget budget) {
        var nav = mob.getNavigation();
        boolean moving = !nav.isDone();
        if (moving && goal!=null && !goal.equals(target) && tick-plannedAt<9 && goal.distSqr(target)<=4) return true;
        if (!check(target,mob.position(),tick,moving)) return moving;
        if (!budget.take(tick)) {
            if (moving) nav.stop();
            retry = tick + 1 + Math.floorMod(mob.getId(), 5);
            return false;
        }
        if (moving) nav.stop();
        boolean side = trySide();
        Set<BlockPos> goals = new LinkedHashSet<>();
        BlockPos here = mob.blockPosition();
        if (side) {
            Direction forward = Direction.getNearest(target.getX()-here.getX(), 0, target.getZ()-here.getZ());
            if (!forward.getAxis().isHorizontal()) forward = Direction.NORTH;
            Direction turn = ((failures / 2 + mob.getId()) & 1) == 0 ? forward.getClockWise() : forward.getCounterClockWise();
            for (int step : new int[]{2,1}) {
                BlockPos p = here.relative(turn, step);
                for (int y : new int[]{0,1,-1}) if (safe(mob,p.above(y))) goals.add(p.above(y));
            }
        }
        if (goals.isEmpty()) {
            side = false;
            Vec3 delta = Vec3.atBottomCenterOf(target).subtract(mob.position());
            boolean far=delta.lengthSqr()>22*22 || !mob.level().isLoaded(target);
            BlockPos center=far?BlockPos.containing(mob.position().add(delta.normalize().scale(15))):target;
            int radius = far ? 1 : Math.min(2, (int)reach);
            for (int x=-radius; x<=radius; x++) for (int z=-radius; z<=radius; z++) {
                for (int y : new int[]{0,1,-1}) {
                    if (!far && x*x + z*z + (y-0.5)*(y-0.5) > reach*reach) continue;
                    BlockPos p = center.offset(x,y,z);
                    if (p.equals(here) || !mob.level().isLoaded(p)) continue;
                    if (safe(mob,p) && (far || clear(mob,target,Vec3.atBottomCenterOf(p).add(0,mob.getEyeHeight(),0)))) {
                        goals.add(p);
                        break;
                    }
                }
            }
            // Never replace a failed shore/landing check with an unchecked target.
            if (goals.isEmpty() && far) {
                for (int step:new int[]{10,6}) {
                    var closer=BlockPos.containing(mob.position().add(delta.normalize().scale(step)));
                    for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++)
                        for (int y:new int[]{0,1,-1,2,-2}) {
                            var p=closer.offset(x,y,z);
                            if (safe(mob,p)) {goals.add(p);break;}
                        }
                    if (!goals.isEmpty()) break;
                }
                if (goals.isEmpty() && safe(mob,target)) goals.add(target);
            }
        }
        detour = side;
        Path path = goals.isEmpty() ? null : budget.find(mob,target,reach,goals,tick,side || failures>0);
        if (path == null || path.getEndNode() == null || path.getNodeCount() < 2
                || !usable(path.canReach(), here.distSqr(target), path.getEndNode().asBlockPos().distSqr(target), side)
                || !dry(mob,path) || failures<4 && DangerMap.crosses(mob,path) || !nav.moveTo(path, speed)) {
            reject(tick);
            return false;
        }
        plannedAt=tick;
        retry=tick+5;
        return true;
    }
}
