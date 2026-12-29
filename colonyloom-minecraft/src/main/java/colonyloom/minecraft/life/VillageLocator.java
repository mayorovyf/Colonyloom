package colonyloom.minecraft.life;

import java.util.*;
import net.minecraft.server.level.ServerLevel;

public final class VillageLocator {
    public record Site(String name,int x,int z,boolean ruin) {
        public long distance2(int px,int pz) {
            long dx=(long)x-px,dz=(long)z-pz;
            return dx*dx+dz*dz;
        }
    }
    public static List<Site> sites(MinecraftLifeService s,ServerLevel level) {
        String dim=level.dimension().location().toString();
        List<Site> result=new ArrayList<>();
        for (var c:s.registry().colonies()) {
            var t=c.territory();
            if (!c.available() || !dim.equals(t.dimension()) || !WarRules.independent(c)) continue;
            result.add(new Site(c.name(),(int)Math.floorDiv((long)t.minX()+t.maxX()+1,2),
                    (int)Math.floorDiv((long)t.minZ()+t.maxZ()+1,2),false));
        }
        if (level==s.server().overworld()) {
            var colonies=s.registry().colonies();
            for (var site:Ruins.of(level).sites()) {
                var point=new colonyloom.core.colony.WorldPosition(dim,site.x(),0,site.z());
                if (colonies.stream().noneMatch(c->c.territory().contains(point))) result.add(site);
            }
        }
        return result;
    }
    public static Site nearest(List<Site> sites,int x,int z,boolean ruin) {
        Site best=null;
        long distance=Long.MAX_VALUE;
        for (var site:sites) {
            if (site.ruin()!=ruin) continue;
            long d=site.distance2(x,z);
            if (d<distance) { best=site; distance=d; }
        }
        return best;
    }
    public static boolean nearby(boolean previous,long distance2) {
        return distance2<=(previous?192L*192:128L*128);
    }
    public static int frame(double dx,double dz,double yaw) {
        if (dx*dx+dz*dz<1) return 0;
        double angle=Math.toDegrees(Math.atan2(-dx,dz))-yaw;
        return 1+Math.floorMod(Math.round(angle*32/360),32);
    }
}
