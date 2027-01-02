package colonyloom.minecraft.life;

import colonyloom.core.colony.Territory;
import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.content.ActivityDefinition.Place;
import colonyloom.core.life.state.LifeState;
import colonyloom.gameplay.life.DailyLife;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;

final class TownRoutes {
    private static final int SIDES=16;
    private static final class Trip {
        int turn,sector=-1;
        long next,until,lookAround;
        BlockPos watch, last, start;
        long lastMove;
    }
    private final Map<LifeState,Trip> visits=new WeakHashMap<>();
    private final MinecraftLifeService service;
    TownRoutes(MinecraftLifeService service) {this.service=service;}

    static BlockPos edge(Territory area,int i,int y) {
        int inset=Math.min(4,Math.min(area.maxX()-area.minX(),area.maxZ()-area.minZ())/6);
        int a=area.minX()+inset,b=area.maxX()-inset,c=area.minZ()+inset,d=area.maxZ()-inset;
        int n=Math.floorMod(i,SIDES);
        int dx=(b-a)*(n%4)/4,dz=(d-c)*(n%4)/4;
        return switch(n/4) {
            case 0 -> new BlockPos(a+dx,y,c);
            case 1 -> new BlockPos(b,y,c+dz);
            case 2 -> new BlockPos(b-dx,y,d);
            default -> new BlockPos(a,y,d-dz);
        };
    }

    private static BlockPos landing(Mob mob,LifeState state,Territory area,BlockPos near) {
        if (!(mob.level() instanceof ServerLevel level)) return null;
        BlockPos best=null;
        double score=Double.MAX_VALUE;
        for (int attempt=0;attempt<8;attempt++) {
            int dx=attempt==0?0:mob.getRandom().nextInt(9)-4;
            int dz=attempt==0?0:mob.getRandom().nextInt(9)-4;
            var at=near.offset(dx,0,dz);
            if (at.getX()<area.minX() || at.getX()>area.maxX() || at.getZ()<area.minZ() || at.getZ()>area.maxZ()
                    || !level.isLoaded(at)) continue;
            int height=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,at.getX(),at.getZ());
            if (Math.abs(height-mob.getY())>9) continue;
            var p=new BlockPos(at.getX(),height,at.getZ());
            var floor=level.getBlockState(p.below());
            if (floor.is(net.minecraft.tags.BlockTags.LOGS) || floor.is(net.minecraft.tags.BlockTags.STAIRS)
                    || floor.is(net.minecraft.tags.BlockTags.LEAVES) || !ResidentRoute.safe(mob,p)) continue;
            if (DangerMap.risk(level,state.colonyId(),p,!level.isDay(),mob.getArmorValue()>0)>.28) continue;
            var road=floor.is(net.minecraft.world.level.block.Blocks.DIRT_PATH)
                    || floor.is(net.minecraft.world.level.block.Blocks.COARSE_DIRT)
                    || floor.is(net.minecraft.world.level.block.Blocks.GRAVEL);
            double cost=dx*dx+dz*dz+Math.abs(mob.getY()-height)*6-(road?18:0);
            if (cost<score) {score=cost;best=p;}
            if (score<=-15) break;
        }
        return best;
    }

    static BlockPos leg(BlockPos origin,BlockPos destination,int range) {
        double dx=destination.getX()-origin.getX(),dz=destination.getZ()-origin.getZ();
        double distance=Math.hypot(dx,dz);
        if (distance<=range) return destination;
        return origin.offset((int)Math.round(dx*range/distance),0,(int)Math.round(dz*range/distance));
    }

    WorldPosition outing(LifeState s,Mob actor,boolean initial) {
        var area=service.territory(s.colonyId());
        var trip=visits.computeIfAbsent(s,key->new Trip());
        long now=service.gameTime();
        if (area==null || !area.dimension().equals(actor.level().dimension().location().toString())
                || initial && now<trip.next || actor.isInWater() || actor.isSleeping() || s.child()
                || !actor.level().isDay() || actor.level().isRaining()) return null;
        if (initial) trip.next=now+300;
        int seed=s.citizenId().hashCode();
        int n=trip.turn++;
        BlockPos desired=null;
        if ((n&1)==0) {
            Place hobby=switch(DailyLife.favorite(s)) {
                case BOOKS -> Place.BOOKS;
                case NATURE -> Place.GARDEN;
                case MUSIC -> Place.MUSIC;
                case COMPANY -> Place.BELL;
                case SPORT -> Place.TREES;
                case CRAFT,BUILD -> Place.WORKBENCH;
                case ART -> Place.VIEW;
            };
            var points=service.places(s.colonyId(),hobby);
            if (!points.isEmpty()) {
                var point=points.get(Math.floorMod(seed+n,points.size()));
                var goal=new BlockPos(point.x(),point.y(),point.z());
                if (goal.distSqr(actor.blockPosition())>=64) desired=goal;
            }
        }
        if (desired==null) {
            var edge=edge(area,seed+n*5,actor.getBlockY());
            double weight=Math.floorMod(seed+n,4)==0?1:.45+.12*Math.floorMod(seed+3*n,4);
            desired=BlockPos.containing((area.minX()+area.maxX())*.5*(1-weight)+edge.getX()*weight,
                    actor.getY(),(area.minZ()+area.maxZ())*.5*(1-weight)+edge.getZ()*weight);
        }
        if (!initial && n%4==3 && trip.start!=null) desired=trip.start;
        if (initial || trip.start==null) trip.start=actor.blockPosition().immutable();
        int range=(initial?14:10)+Math.floorMod(seed+7*n,8);
        BlockPos p=landing(actor,s,area,leg(actor.blockPosition(),desired,range));
        if (p==null || p.distSqr(actor.blockPosition())<36) return null;
        if (initial) trip.next=now+1100+Math.floorMod(seed+n*97,900);
        return new WorldPosition(area.dimension(),p.getX(),p.getY(),p.getZ());
    }

    void patrol(WorkContext c) {
        var area=service.territory(c.post().colony());
        if (area==null) {c.pause(40);return;}
        var unit=c.body();
        var trip=visits.computeIfAbsent(c.worker(),key->new Trip());
        int direction=(c.worker().citizenId().hashCode()&1)==0?1:-1;
        if (trip.sector<0) {
            double best=Double.MAX_VALUE;
            for (int i=0;i<SIDES;i++) {
                double d=edge(area,i,unit.getBlockY()).distSqr(unit.blockPosition());
                if (d<best) {trip.sector=i;best=d;}
            }
        }
        if (c.tick()<trip.lookAround) {c.pause(10);return;}
        if (trip.last==null || trip.last.distSqr(unit.blockPosition())>=4) {
            trip.last=unit.blockPosition();
            trip.lastMove=c.tick();
        }
        if (trip.watch==null || c.tick()>=trip.until || c.tick()-trip.lastMove>=120 || !c.level().isLoaded(trip.watch)
                || !ResidentRoute.safe(unit,trip.watch)) {
            trip.watch=null;
            for (int i=0;i<3 && trip.watch==null;i++) {
                var target=edge(area,trip.sector,unit.getBlockY());
                trip.sector=Math.floorMod(trip.sector+direction,SIDES);
                trip.watch=landing(unit,c.worker(),area,target);
            }
            trip.last=unit.blockPosition();
            trip.lastMove=c.tick();
            trip.until=c.tick()+480;
        }
        if (trip.watch==null) {c.idle("Ищу проход вдоль границы");return;}
        c.busy("Обхожу границу поселения");
        if (unit.blockPosition().distSqr(trip.watch)<9) {
            c.look(trip.watch);
            c.learn(colonyloom.core.life.content.Skill.ATHLETICS);
            trip.lookAround=c.tick()+20+unit.getRandom().nextInt(35);
            trip.watch=null;
        } else c.reach(trip.watch,1.8);
        c.pause(12);
    }
}
