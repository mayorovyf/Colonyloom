package colonyloom.minecraft.life;

import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Persist new terrain offered by chunk generation, never populate arbitrary old chunks. */
final class VillageQueue extends SavedData {
    static final int LIMIT = 4096;
    private final LinkedHashMap<BlockPos,Integer> pending = new LinkedHashMap<>();

    private static final int ALL=(1<<25)-1;
    private boolean newWorld;
    void markNewWorld() { newWorld=true; setDirty(); }
    boolean takeNewWorld() {
        if (!newWorld) return false;
        newWorld=false;
        setDirty();
        return true;
    }

    private final LinkedHashMap<Long,Long> fresh=new LinkedHashMap<>();
    void generated(int x,int z,long time) {
        fresh.putLast(net.minecraft.world.level.ChunkPos.asLong(x,z),time);
        if (fresh.size()>4096) fresh.pollFirstEntry();
    }
    boolean untouched(ServerLevel level,BlockPos p) {
        for (int x=(p.getX()-15)>>4;x<=(p.getX()+15)>>4;x++) for (int z=(p.getZ()-14)>>4;z<=(p.getZ()+14)>>4;z++) {
            var time=fresh.get(net.minecraft.world.level.ChunkPos.asLong(x,z));
            if (time==null || level.getGameTime()-time>600) return false;
        }
        for (var player:level.players())
            if (Math.hypot(player.getX()-p.getX(),player.getZ()-p.getZ())<48) return false;
        return true;
    }
    static VillageQueue of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(VillageQueue::new,
                (tag,provider)->read(tag),null),"colonyloom_pending_villages");
    }
    static VillageQueue read(CompoundTag tag) {
        VillageQueue q = new VillageQueue();
        long[] keys = tag.getLongArray("Centers");
        int[] values = tag.getIntArray("Attempts");
        q.newWorld=tag.getBoolean("NewWorld");
        boolean masks=tag.getBoolean("Masks");
        for (int i=0;i<Math.min(LIMIT, Math.min(keys.length,values.length));i++) {
            int v=values[i];
            if (v<0 || v>=(masks?ALL:25)) continue;
            q.pending.put(BlockPos.of(keys[i]),masks?v:(1<<v)-1);
        }
        return q;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        tag.putBoolean("Masks",true);
        tag.putBoolean("NewWorld",newWorld);
        tag.putLongArray("Centers",pending.keySet().stream().mapToLong(BlockPos::asLong).toArray());
        tag.putIntArray("Attempts",pending.values().stream().mapToInt(Integer::intValue).toArray());
        return tag;
    }
    void offer(BlockPos center) {
        if (pending.putIfAbsent(center,0)!=null) return;
        if (pending.size()>LIMIT) pending.pollFirstEntry();
        setDirty();
    }
    static BlockPos candidate(BlockPos center,int attempt) {
        if (attempt==0) return center;
        int ring = attempt<9 ? 1 : 2;
        int n=attempt-(ring==1?1:9);
        int edge=n/(2*ring), along=n%(2*ring)-ring;
        return switch(edge) {
            case 0 -> center.offset(16*along,0,-16*ring);
            case 1 -> center.offset(16*ring,0,16*along);
            case 2 -> center.offset(-16*along,0,16*ring);
            default -> center.offset(-16*ring,0,-16*along);
        };
    }
    enum Result { RETRY, NEXT, DONE }
    void process(java.util.function.Function<BlockPos,Result> check) {
        process(p->true,check);
    }

    // Only reject a plot permanently once it has actually been examined.
    void process(java.util.function.Predicate<BlockPos> ready,java.util.function.Function<BlockPos,Result> check) {
        int count=Math.min(64,pending.size());
        for (int i=0;i<count;i++) {
            var entry=pending.firstEntry();
            var center=entry.getKey();
            int mask=entry.getValue();
            pending.putLast(center,mask);
            for (int attempt=0;attempt<25;attempt++) {
                if ((mask & (1<<attempt))!=0) continue;
                BlockPos at=candidate(center,attempt);
                if (!ready.test(at)) continue;
                Result result=check.apply(at);
                if (result==Result.RETRY) break;
                mask|=1<<attempt;
                if (result==Result.DONE || mask==ALL) pending.remove(center);
                else pending.putLast(center,mask);
                setDirty();
                return;
            }
        }
    }
}
