package colonyloom.minecraft.life;

import java.util.*;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.levelgen.Heightmap;

/** Use the seed's terrain sampler before requesting any actual chunks. */
final class VillageSurvey {
    static final List<Integer> RADII=List.of(128,192,288,432,640,960,1344);
    static final int MAX_SITES=12;
    static final int WATER=-1, STEEP=-2;
    private static final int[][] SAMPLES={{0,0},{-12,-10},{12,10},{12,-10},{-12,10}};
    record Candidate(BlockPos pos,int score) {}
    record Ring(List<Candidate> dry,int water,int steep) {}
    static List<BlockPos> ring(BlockPos spawn,long seed,int radius) {
        if (radius==128) return VillageLayout.startingSites(spawn,seed);
        int spokes=radius<300?12:radius<900?16:24;
        int x=Math.floorDiv(spawn.getX()+8,16)*16,z=Math.floorDiv(spawn.getZ()+8,16)*16;
        var points=new ArrayList<BlockPos>();
        double angle=new Random(seed^radius).nextDouble()*2*Math.PI;
        for (int i=0;i<spokes;i++) {
            double theta=angle+i*2*Math.PI/spokes;
            int dx=(int)Math.round(Math.cos(theta)*radius/16.0)*16;
            int dz=(int)Math.round(Math.sin(theta)*radius/16.0)*16;
            points.add(new BlockPos(x+dx,0,z+dz));
        }
        return points;
    }
    static int relief(int sea,IntBinaryOperator bottom) {
        int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        for (var point:SAMPLES) {
            int y=bottom.applyAsInt(point[0],point[1]);
            if (y<sea) return WATER;
            min=Math.min(min,y);
            max=Math.max(max,y);
            if (max-min>8) return STEEP;
        }
        return max-min+(min<=sea?4:0);
    }
    static Ring rank(ServerLevel level,int radius) {
        var source=level.getChunkSource();
        var gen=source.getGenerator();
        var random=source.randomState();
        var dry=new ArrayList<Candidate>();
        int water=0,steep=0;
        for (var at:ring(level.getSharedSpawnPos(),level.getSeed(),radius)) {
            if (!Frontier.inside(level,at)) continue;
            int x=at.getX(),z=at.getZ();
            int score=relief(gen.getSeaLevel(),(dx,dz)->gen.getBaseHeight(x+dx,z+dz,
                    Heightmap.Types.OCEAN_FLOOR_WG,level,random));
            if (score==WATER) { water++; continue; }
            if (score==STEEP) { steep++; continue; }
            var biome=gen.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(gen.getSeaLevel()+8),
                    QuartPos.fromBlock(z),random.sampler());
            if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER)) score+=15;
            if (biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_JUNGLE)) score+=10;
            if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA)) score+=6;
            dry.add(new Candidate(at,score));
        }
        dry.sort(Comparator.comparingInt(Candidate::score));
        return new Ring(List.copyOf(dry),water,steep);
    }
}
