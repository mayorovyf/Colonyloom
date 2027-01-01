package colonyloom.minecraft.life;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Path;

/** Eight-block cells. Heat decays in game time even if a resident dies or a chunk unloads. */
final class DangerMap {
    private static final Map<Mob,UUID> owners=new WeakHashMap<>();
    private static final Map<ServerLevel,Map<UUID,Cells>> cache=new WeakHashMap<>();
    private static final int CAP=64;
    static final class Cells {
        final LinkedHashMap<Long,Long> deadlines=new LinkedHashMap<>();
        Cells(long[] stored) {
            for (int i=0;i+1<stored.length && deadlines.size()<CAP;i+=2) deadlines.put(stored[i],stored[i+1]);
        }
        long[] save() {
            long[] a=new long[deadlines.size()*2]; int i=0;
            for (var entry:deadlines.entrySet()) {a[i++]=entry.getKey();a[i++]=entry.getValue();}
            return a;
        }
        static long key(BlockPos p,boolean night,boolean gear) {
            return BlockPos.asLong(p.getX()>>3,(night?2:0)+(gear?1:0),p.getZ()>>3);
        }
        void mark(BlockPos p,long now,boolean night,boolean gear,boolean death) {
            long k=key(p,night,gear);
            long prior=deadlines.getOrDefault(k,now);
            deadlines.remove(k);
            if (deadlines.size()>=CAP) deadlines.remove(deadlines.keySet().iterator().next());
            deadlines.put(k,Math.min(now+48000,Math.max(now,prior)+(death?24000:7000)));
        }
        double score(BlockPos p,long now,boolean night,boolean gear) {
            double total=0;
            for (int i=0;i<4;i++) {
                boolean dark=(i&2)!=0,armored=(i&1)!=0;
                long left=deadlines.getOrDefault(key(p,dark,armored),0L)-now;
                if (left<=0) continue;
                total+=Math.min(.6,left/20000.0)*(night==dark?1:.4)*(gear && !armored?.5:1);
            }
            return Math.min(.7,total);
        }
    }
    static void attach(Mob mob,ServerLevel world,UUID colony) {owners.put(mob,colony);}
    private static Cells cells(ServerLevel level,UUID id) {
        return cache.computeIfAbsent(level,k->new HashMap<>()).computeIfAbsent(id,
                k->new Cells(Realms.of(level).state(id).getLongArray("dangerCells")));
    }
    static void mark(ServerLevel level,UUID id,BlockPos pos,boolean gear,boolean death,boolean hostile) {
        var c=cells(level,id);
        c.mark(pos,level.getGameTime(),!level.isDay(),gear,death);
        var realms=Realms.of(level);
        var data=realms.state(id);
        data.putLongArray("dangerCells",c.save());
        long now=level.getGameTime();
        if (hostile && (now-data.getLong("lastIncident")>=160 || !data.contains("lastIncident"))) {
            int number=now-data.getLong("lastIncident")>24000?0:data.getInt("incidents");
            data.putInt("incidents",Math.min(20,number+1));
            data.putLong("lastIncident",now);
        }
        realms.setDirty();
    }
    static double risk(ServerLevel level,UUID id,BlockPos p,boolean dark,boolean gear) {
        return cells(level,id).score(p,level.getGameTime(),dark,gear);
    }
    static boolean crosses(Mob actor,Path path) {
        var id=owners.get(actor);
        if (id==null || !(actor.level() instanceof ServerLevel level)) return false;
        var map=cells(level,id);
        if (map.deadlines.isEmpty()) return false;
        long now=level.getGameTime();
        boolean night=!level.isDay(),gear=actor.getArmorValue()>0;
        double limit=Math.max(.29,map.score(actor.blockPosition(),now,night,gear)+.02);
        for (int i=1;i<Math.min(24,path.getNodeCount());i++)
            if (map.score(path.getNodePos(i),now,night,gear)>limit) return true;
        return false;
    }
}
