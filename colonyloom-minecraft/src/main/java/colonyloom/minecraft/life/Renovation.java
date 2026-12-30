package colonyloom.minecraft.life;

import colonyloom.core.life.structure.BuildCell;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.core.life.structure.BuildPlan;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import static colonyloom.core.life.structure.BuildMaterial.*;
import static colonyloom.core.life.structure.BuildDesigns.teen_pro_YT_DOOR_X;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/** Immutable deltas shared by the worker, estimates, collision bounds and model. */
public final class Renovation {
    public static Item block(int tier) {
        return switch (tier) {
            case 1 -> Items.STONE_BRICKS;
            case 2 -> Items.POLISHED_ANDESITE;
            case 3 -> Items.DEEPSLATE_BRICKS;
            case 4 -> Items.POLISHED_BLACKSTONE_BRICKS;
            default -> throw new IllegalArgumentException("Invalid upgrade tier");
        };
    }

    static int section(int x,int z) { return 1+Math.floorMod(x+z,4); }
    static boolean foundation(BuildCell c) { return c.y()==-1 && c.material()==BuildMaterial.STONE; }

    static List<BuildCell> cells(BuildPlan plan,int tier) {
        var base=plan.cells().stream().filter(Renovation::foundation).toList();
        if (base.isEmpty()) {
            // Fields and pens are built on bare ground. Reinforce the soil below the fence.
            base=plan.cells().stream().filter(c->c.y()==0 &&
                    (c.material()==BuildMaterial.FENCE || c.material()==BuildMaterial.LOG))
                    .map(c->new BuildCell(c.x(),-1,c.z(),BuildMaterial.STONE,0)).toList();
        }
        return base.stream().filter(c->section(c.x(),c.z())==tier).toList();
    }

    static boolean installed(BuildCell c,BlockState state) {
        return foundation(c) && state.getBlock().asItem()==block(section(c.x(),c.z()));
    }

    public record Detail(BuildCell cell,int tier) {
        public BlockPos pos() {return new BlockPos(cell.x(),cell.y(),cell.z());}
        public boolean addition() {return cell.y()>=0 && cell.material()==CLEAR;}
        boolean installed(BlockState state) {return state.getBlock().asItem()==block(tier);}
    }
    private record Design(List<List<Detail>> stages,List<Detail> all,Map<BlockPos,Detail> positions,int height) {}
    private static final Map<BuildPlan,Design> CACHE=new ConcurrentHashMap<>();
    private static Design design(BuildPlan plan) {return CACHE.computeIfAbsent(plan,Renovation::designFor);}
    public static List<Detail> work(BuildPlan p,int tier) {return design(p).stages.get(tier-1);}
    public static List<Detail> details(BuildPlan p) {return design(p).all;}
    public static int maxY(BuildPlan p) {return design(p).height;}
    static Detail detail(BuildPlan p,BuildCell c) {return design(p).positions.get(new BlockPos(c.x(),c.y(),c.z()));}
    static boolean upgraded(BuildPlan p,BuildCell c,int tier) {
        if (tier<=1) return false;
        var part=detail(p,c);
        return part!=null && part.tier()<tier;
    }
    static int missing(net.minecraft.server.level.ServerLevel level,colonyloom.minecraft.life.block.ColonyBlockEntity hut,int tier) {
        int turns=ColonySites.turns(hut.getBlockState().getValue(colonyloom.minecraft.life.block.ColonyBlock.teen_pro_YT_FACING));
        int needed=0;
        for (var part:work(ColonySites.kind(hut.getBlockState()).plan(),tier)) {
            var c=part.cell();
            var pos=ColonySites.world(hut.origin(),turns,c.x(),c.y(),c.z());
            if (!level.isLoaded(pos)) {needed++;continue;}
            var state=level.getBlockState(pos);
            if (!part.installed(state) && (!hut.repairing() || ColonySites.repairSpace(state))) needed++;
        }
        return needed;
    }
    static String change(BuildPlan p,int tier) {
        boolean yard=p.at(teen_pro_YT_DOOR_X-1,0,1)==FENCE;
        boolean shrine=p.id().equals("mystical_site") || p.id().equals("nether_worker");
        if (shrine) return switch(tier) {
            case 1 -> "Основания колонн";
            case 2 -> "Облицовка колонн";
            case 3 -> "Капители колонн";
            default -> "Входная арка";
        };
        return switch(tier) {
            case 1 -> yard?"Каменные опоры ограды":"Каменный цоколь";
            case 2 -> yard?"Арка над входом":"Облицовка опор";
            case 3 -> yard?"Укрепление ограды":"Верхний пояс стен";
            default -> yard?"Башенки у ворот":"Навершие и парапет";
        };
    }

    private static Design designFor(BuildPlan p) {
        var stages=new ArrayList<List<Detail>>();
        var positions=new LinkedHashMap<BlockPos,Detail>();
        int door=teen_pro_YT_DOOR_X;
        boolean yard=p.at(door-1,0,1)==FENCE;
        boolean shrine=p.id().equals("mystical_site") || p.id().equals("nether_worker");
        int front=1,back=yard||shrine?p.maxZ():p.maxZ()-1;
        int left=yard||shrine?p.minX():p.minX()+1,right=yard||shrine?p.maxX():p.maxX()-1;
        for (int t=1;t<=4;t++) {
            // Keep the old foundation order at the start of every saved job.
            for (var c:cells(p,t)) put(positions,new Detail(c,t));
            for (var c:p.cells()) {
                int x=c.x(),y=c.y(),z=c.z();
                if (y<0 || c.material()==CLEAR) continue;
                boolean end=x==left || x==right;
                boolean side=z==front || z==back;
                boolean edge=end || side;
                if (!edge) continue;
                int phase=0;
                switch(c.material()) {
                    case STONE,LOG,PLANKS,WOOL -> {
                        if (y==0) phase=1;
                        else if (shrine) phase=y==1?2:3;
                        else if (end && side || z==front && Math.abs(x-door)==1) phase=2;
                        else if (y==2) phase=3;
                    }
                    case FENCE -> {
                        if (yard && z==front && Math.abs(x-door)==1) phase=2;
                        else if ((x+z)%2==0 || !yard) phase=3;
                    }
                    case SLAB -> {
                        if (!yard && y==p.maxY() && (x==p.minX() || x==p.maxX() || z==p.minZ() || z==p.maxZ())) phase=3;
                    }
                    default -> {}
                }
                if (phase==t) put(positions,new Detail(c,t));
            }
            if (yard && t==2) {
                for (int x:new int[]{door-1,door+1}) for (int y=1;y<=2;y++) add(p,positions,x,y,front,t);
                add(p,positions,door,2,front,t);
            }
            if (t==4) {
                if (yard) {
                    for (int x:new int[]{door-1,door+1}) for (int y=3;y<=4;y++) add(p,positions,x,y,front,t);
                    add(p,positions,door,3,front,t);
                } else if (shrine) {
                    for (int x:new int[]{left+1,right-1}) for (int y=0;y<=3;y++) add(p,positions,x,y,front,t);
                    add(p,positions,door,3,front,t);
                    add(p,positions,door,4,front,t);
                } else {
                    crown(p,positions,t);
                }
            }
            int phase=t;
            stages.add(positions.values().stream().filter(c->c.tier()==phase).toList());
        }
        int height=positions.keySet().stream().mapToInt(BlockPos::getY).max().orElse(0);
        return new Design(List.copyOf(stages),List.copyOf(positions.values()),Map.copyOf(positions),Math.max(height,p.maxY()));
    }

    private static void crown(BuildPlan p, Map<BlockPos,Detail> out,int t) {
        int y=p.maxY(),cx=(p.maxX()+p.minX())/2,cz=(p.maxZ()+p.minZ())/2;
        boolean flat=p.at(p.minX(),y,p.minZ())==SLAB || p.at(p.minX(),y-1,p.minZ())==STONE;
        if (flat) {
            // Shed fascias and the four sentry posts of open towers.
            for (int x:new int[]{p.minX(),p.maxX()}) for (int z:new int[]{p.minZ(),p.maxZ()}) {
                int bottom=p.at(x,y,z)==null?y:y+1;
                for (int h=bottom;h<=y+2;h++) add(p,out,x,h,z,t);
                add(p,out,x+Integer.signum(cx-x),y+1,z,t);
                add(p,out,x,y+1,z+Integer.signum(cz-z),t);
            }
            return;
        }
        if (p.at(cx,y,cz)==SLAB) {
            // Pointed roof of a watchtower.
            for (int h=y+1;h<=y+3;h++) add(p,out,cx,h,cz,t);
            for (int sign:new int[]{-1,1}) {
                add(p,out,cx+sign,y+1,cz,t);
                add(p,out,cx,y+1,cz+sign,t);
            }
            return;
        }
        // Follow the long axis of the gable. The two end finials rise over the ridge.
        boolean alongZ=p.maxX()-p.minX()<=p.maxZ()-p.minZ();
        int half=(alongZ?p.maxZ()-p.minZ():p.maxX()-p.minX())/2;
        for (int i=-half;i<=half;i++) {
            int x=cx+(alongZ?0:i),z=cz+(alongZ?i:0);
            if (p.at(x,y,z)==null) continue;
            add(p,out,x,y+1,z,t);
            if (Math.abs(i)==half-1) add(p,out,x,y+2,z,t);
        }
    }

    private static void add(BuildPlan p,Map<BlockPos,Detail> out,int x,int y,int z,int tier) {
        if (p.at(x,y,z)==null) put(out,new Detail(new BuildCell(x,y,z,CLEAR,0),tier));
    }
    private static void put(Map<BlockPos,Detail> out,Detail part) {
        out.putIfAbsent(part.pos(),part);
    }
}
