package colonyloom.minecraft.life;

import colonyloom.core.colony.Territory;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import static net.minecraft.world.level.block.Blocks.*;

final class Ruins extends SavedData {
    private final Map<Long,VillageLocator.Site> sites=new LinkedHashMap<>();
    private Ruins() {}
    static Ruins of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Ruins::new,(tag,provider)->{
            Ruins data=new Ruins();
            for (long key:tag.getLongArray("Centers")) data.add(BlockPos.of(key));
            return data;
        },null),"colonyloom_ruins");
    }
    Collection<VillageLocator.Site> sites() { return sites.values(); }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        tag.putLongArray("Centers",sites.keySet().stream().mapToLong(Long::longValue).toArray());
        return tag;
    }
    boolean intersects(Territory territory) {
        for (var s:sites.values()) {
            if (s.x()+11>=territory.minX() && s.x()-11<=territory.maxX()
                    && s.z()+11>=territory.minZ() && s.z()-11<=territory.maxZ()) return true;
        }
        return false;
    }
    boolean contains(BlockPos pos) { return sites.containsKey(pos.asLong()); }
    void remove(BlockPos pos) { if (sites.remove(pos.asLong())!=null) setDirty(); }
    private void add(BlockPos center) {
        sites.put(center.asLong(),new VillageLocator.Site(name(center.getX(),center.getZ()),center.getX(),center.getZ(),true));
    }
    static String name(int x,int z) {
        String[] names={"Старый Бор","Дальний Брод","Мшистый Дол","Пепельный Яр","Тихий Лог","Сухие Ключи","Пустошь","Чёрная Балка","Старая Гать"};
        return names[Math.floorMod(Long.hashCode(mix(19,x,z)),names.length)];
    }
    private static long mix(long seed,int x,int z) {
        long a=seed ^ ((long)x*341873128712L) ^ ((long)z*132897987541L);
        a=(a^(a>>>30))*0xbf58476d1ce4e5b9L;
        a=(a^(a>>>27))*0x94d049bb133111ebL;
        return a^(a>>>31);
    }
    static boolean candidate(long seed,int x,int z) { return Math.floorMod(mix(seed,x,z),5)==0; }

    static void generate(MinecraftLifeService service,ServerLevel level,BlockPos at) {
        int x=at.getX(), z=at.getZ();
        BlockPos spawn=level.getSharedSpawnPos();
        if (Math.hypot(x-spawn.getX(),z-spawn.getZ())<192 || !level.getWorldBorder().isWithinBounds(at.offset(-7,0,-7))
                || !level.getWorldBorder().isWithinBounds(at.offset(7,0,7)) || !level.getChunkAt(at).getBlockEntities().isEmpty()) return;
        Territory site=new Territory(level.dimension().location().toString(),x-8,z-8,x+15,z+15);
        for (var c:service.registry().colonies()) if (site.overlaps(c.territory())) return;
        Ruins data=of(level);
        if (data.sites.values().stream().anyMatch(s->s.x()==x+4 && s.z()==z+4)) return;
        // Examine only this newly generated chunk. Reject occupied, wet or steep sites before writing.
        int[][] ground=new int[15][15];
        int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
        for (int i=0;i<15;i++) for (int j=0;j<15;j++) {
            int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING,x+i-7,z+j-7);
            BlockPos p=new BlockPos(x+i-7,y,z+j-7);
            var soil=level.getBlockState(p.below());
            if (!soil.is(GRASS_BLOCK) && !soil.is(DIRT) && !soil.is(PODZOL) && !soil.is(COARSE_DIRT)) return;
            ground[i][j]=y;
            low=Math.min(low,y);
            high=Math.max(high,y);
            if (high-low>2 || level.isOutsideBuildHeight(p.above(7))) return;
            for (int h=0;h<=7;h++) {
                var state=level.getBlockState(p.above(h));
                if (!state.isAir() && !state.is(SHORT_GRASS) && !state.is(TALL_GRASS) && !state.is(SNOW)) return;
            }
        }
        if (!level.getEntities((net.minecraft.world.entity.Entity)null,new AABB(x-7,low,z-7,x+8,high+6,z+8),e->e instanceof net.minecraft.world.entity.player.Player).isEmpty()) return;
        Random rng=new Random(mix(level.getSeed(),x,z));
        RuinsLayout layout=new RuinsLayout(level,new BlockPos(x,high,z),ground,rng);
        layout.build();
        BlockPos hall=new BlockPos(x+4,high+1,z+4);
        var block=colonyloom.minecraft.life.block.ColonyBlocks.block(colonyloom.minecraft.life.block.ColonyBlockKind.TOWN_HALL);
        if (block==null || !level.setBlockAndUpdate(hall,block.defaultBlockState())) return;
        if (!(level.getBlockEntity(hall) instanceof colonyloom.minecraft.life.block.ColonyBlockEntity entity)) return;
        entity.anchor(ColonySites.planOrigin(hall,net.minecraft.core.Direction.NORTH,colonyloom.minecraft.life.block.ColonyBlockKind.TOWN_HALL));
        // Dormant markers are inside the three ruined rooms. They remain unowned until restoration.
        for (int[] lot:new int[][]{{-4,-4,0},{5,-4,1},{-4,5,2}}) {
            var kind=switch(lot[2]) {
                case 0 -> colonyloom.minecraft.life.block.ColonyBlockKind.RESIDENCE;
                case 1 -> colonyloom.minecraft.life.block.ColonyBlockKind.WAREHOUSE;
                default -> colonyloom.minecraft.life.block.ColonyBlockKind.BUILDER_HUT;
            };
            var marker=new BlockPos(x+lot[0],high+1,z+lot[1]);
            var facing=lot[1]<0?net.minecraft.core.Direction.SOUTH:net.minecraft.core.Direction.NORTH;
            var control=colonyloom.minecraft.life.block.ColonyBlocks.block(kind);
            if (control==null || level.getBlockEntity(marker)!=null) continue;
            if (level.setBlockAndUpdate(marker,control.defaultBlockState().setValue(colonyloom.minecraft.life.block.ColonyBlock.teen_pro_YT_FACING,facing))
                    && level.getBlockEntity(marker) instanceof colonyloom.minecraft.life.block.ColonyBlockEntity sign)
                sign.anchor(ColonySites.planOrigin(marker,facing,kind));
        }
        data.add(hall);
        data.setDirty();
    }

    private record RuinsLayout(ServerLevel level,BlockPos center,int[][] ground,Random random) {
        private void put(int x,int y,int z,Block block) {
            level.setBlock(center.offset(x,y,z),block.defaultBlockState(),Block.UPDATE_CLIENTS);
        }
        private Block rock() { return random.nextBoolean()?MOSSY_COBBLESTONE:COBBLESTONE; }
        private void base(int x,int z,Block top) {
            int dy=ground[x+7][z+7]-center.getY();
            for (int y=dy;y<0;y++) put(x,y,z,rock());
            put(x,0,z,top);
            for (int h=1;h<=2;h++) if (!level.isEmptyBlock(center.offset(x,h,z))) put(x,h,z,AIR);
        }
        private void house(int a,int b,int width,int depth,boolean south,int damage) {
            int breach=random.nextInt(width);
            for (int i=0;i<width;i++) for (int j=0;j<depth;j++) {
                int x=a+i,z=b+j;
                boolean side=i==0 || i==width-1,end=j==0 || j==depth-1;
                base(x,z,side || end?rock():random.nextInt(5)==0?MOSS_BLOCK:SPRUCE_PLANKS);
                if (!side && !end) {
                    if (random.nextInt(10)==0) put(x,1,z,COBWEB);
                    else if (random.nextInt(9)==0) put(x,1,z,MOSS_CARPET);
                    continue;
                }
                if (j==(south?depth-1:0) && i==width/2) continue;
                boolean post=side && end;
                int height=post?2+random.nextInt(3):Math.max(0,random.nextInt(5)-damage);
                if (!post && Math.abs(i-breach)<=1 && j==(south?0:depth-1)) height=0;
                for (int h=1;h<=height;h++) put(x,h,z,post?DARK_OAK_LOG:h==1?rock():OAK_PLANKS);
                if (height>=3 && random.nextBoolean()) put(x,height+1,z,SPRUCE_SLAB);
                else if (height==0 && random.nextBoolean()) put(x,1,z,COBBLESTONE_SLAB);
                else if (height==1 && random.nextBoolean()) put(x,2,z,MOSS_CARPET);
            }
        }
        void build() {
            house(-7,-7,6,6,true,0);
            house(2,-7,6,6,true,1);
            house(-7,2,6,6,false,2);
            for (int k=-7;k<=7;k++) {
                if (random.nextInt(5)!=0) base(k,0,random.nextBoolean()?GRAVEL:COARSE_DIRT);
                if (random.nextInt(5)!=0) base(0,k,random.nextBoolean()?MOSS_BLOCK:COARSE_DIRT);
            }
            for (int i=3;i<=5;i++) for (int j=3;j<=5;j++) {
                base(i,j,rock());
                if (i!=4 || j!=4) put(i,1,j,rock());
            }
            put(3,2,4,OAK_FENCE); put(3,3,4,OAK_FENCE); put(5,2,4,OAK_FENCE);
            put(5,3,4,COBWEB); put(3,4,4,SPRUCE_SLAB); put(4,4,4,SPRUCE_SLAB);
            put(-6,1,-6,BARREL);
            if (level.getBlockEntity(center.offset(-6,1,-6)) instanceof BarrelBlockEntity loot) {
                loot.setItem(2,new ItemStack(Items.WHEAT_SEEDS,2+random.nextInt(5)));
                loot.setItem(12,new ItemStack(Items.STRING,1+random.nextInt(4)));
                loot.setItem(23,new ItemStack(random.nextBoolean()?Items.IRON_NUGGET:Items.BONE_MEAL,2+random.nextInt(4)));
            }
        }
    }
}
