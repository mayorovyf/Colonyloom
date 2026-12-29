package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.core.colony.WorldPosition;
import colonyloom.minecraft.life.Campaign.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.phys.AABB;
import java.util.*;
import static colonyloom.minecraft.life.ColonyStock.Need;

final class Siege {
    static final int R=8;
    private static String key(String id) { return RichText.key("realm."+id); }
    static List<BlockPos> ring(BlockPos center) {
        List<BlockPos> points=new ArrayList<>();
        for (int x=-R;x<=R;x++) for (int z=-R;z<=R;z++)
            if (Math.max(Math.abs(x),Math.abs(z))==R) points.add(center.offset(x,0,z));
        return points;
    }
    private static BlockPos gate(Town town) { return town.hall().origin().south(R); }
    static boolean closed(ServerLevel level,Town town) {
        var tag=Realms.of(level).state(town);
        if (tag.getInt("wallHp")<=0 || tag.getLong("anchor")!=town.hall().origin().asLong() || !level.isLoaded(gate(town))) return false;
        var state=level.getBlockState(gate(town));
        return state.is(Blocks.OAK_FENCE_GATE) && !state.getValue(FenceGateBlock.OPEN);
    }
    static String build(MinecraftLifeService s, ServerLevel level,Town town,String op) {
        var realms=Realms.of(level);
        var tag=realms.state(town);
        var stores=Frontier.stores(s,level,town.id());
        if (op.equals("gate")) {
            var pos=gate(town);
            if (!level.isLoaded(pos) || tag.getLong("anchor")!=town.hall().origin().asLong() || tag.getInt("wallHp")<=0) return key("invalid");
            var gate=level.getBlockState(pos);
            if (!gate.is(Blocks.OAK_FENCE_GATE)) return key("invalid");
            level.setBlockAndUpdate(pos,gate.cycle(FenceGateBlock.OPEN));
            return key("gate");
        }
        if (!op.equals("wall")) {
            if (tag.getInt(op)>=3) return key("full");
            var needs=op.equals("ram")?List.of(Need.of(ItemTags.LOGS,Items.OAK_LOG,8),Need.of(Items.IRON_INGOT,2)):
                    List.of(Need.of(ItemTags.LOGS,Items.OAK_LOG,12),Need.of(Items.IRON_INGOT,4),Need.of(Items.COBBLESTONE,8));
            if (!ColonyStock.take(stores,needs)) return key("short");
            tag.putInt(op,tag.getInt(op)+1); realms.setDirty(); return key("built");
        }
        if (town.hall().enemy()!=null) return key("invalid");
        var gate=gate(town);
        int maxHp=100+15*Realms.tech(town,Science.SIEGE,2);
        boolean repair=tag.contains("anchor") && tag.getLong("anchor")==town.hall().origin().asLong();
        var missing=new ArrayList<BlockPos>();
        for (var base:ring(town.hall().origin())) {
            if (!level.isPositionEntityTicking(base) || !level.getWorldBorder().isWithinBounds(base)
                    || !town.colony().territory().contains(new WorldPosition(level.dimension().location().toString(),base.getX(),base.getY(),base.getZ()))
                    || !level.getBlockState(base.below()).isFaceSturdy(level,base.below(),net.minecraft.core.Direction.UP)) return key("space");
            for (int y=0;y<2;y++) {
                var p=base.above(y);
                var state=level.getBlockState(p);
                if (base.equals(gate) && y==1) { if (!state.isAir()) return key("space"); continue; }
                if (repair && state.is(p.equals(gate)?Blocks.OAK_FENCE_GATE:Blocks.COBBLESTONE)) continue;
                if (!state.isAir() || !level.noCollision(new AABB(p)) || !level.getEntities(null,new AABB(p)).isEmpty()) return key("space");
                missing.add(p);
            }
        }
        int stones=missing.size()-(missing.contains(gate)?1:0);
        List<Need> cost=new ArrayList<>();
        if (stones>0) cost.add(Need.of(Items.COBBLESTONE,stones));
        if (missing.contains(gate)) cost.add(Need.of(Items.OAK_FENCE_GATE,1));
        if (missing.isEmpty() && tag.getInt("wallHp")<maxHp) cost.add(Need.of(Items.COBBLESTONE,8));
        if (!ColonyStock.take(stores,cost)) return key("short");
        for (var p:missing) level.setBlockAndUpdate(p,(p.equals(gate)?Blocks.OAK_FENCE_GATE:Blocks.COBBLESTONE).defaultBlockState());
        tag.putLong("anchor",town.hall().origin().asLong()); tag.putInt("wallHp",maxHp); realms.setDirty();
        return key("built");
    }
    static BlockPos approach(ServerLevel level,Town town) { return closed(level,town)?gate(town).south(2):town.pos(); }

    static int damage(boolean ram,boolean catapult) { return catapult?40:ram?20:2; }

    static boolean assault(MinecraftLifeService service,ServerLevel level,Town a,Town b) {
        if (!closed(level,b)) return true;
        var realms=Realms.of(level);
        var pos=gate(b);
        var target=realms.state(b);
        var stock=realms.state(a);
        var closest=a.units().stream().filter(u->u.isAlive()).min(Comparator.comparingDouble(u->u.blockPosition().distSqr(pos))).orElse(null);
        if (closest==null) return false;
        double distance=closest.blockPosition().distSqr(pos);
        boolean far=distance>25;
        if (distance>32*32 || far && stock.getInt("catapult")==0) return false;
        boolean cat=far && stock.getInt("catapult")>0;
        boolean ram=!far && stock.getInt("ram")>0;
        if (cat || ram) {
            String type=cat?"catapult":"ram";
            stock.putInt(type,stock.getInt(type)-1);
            if (cat) for (int i=0;i<=16;i++) {
                double f=i/16.0;
                level.sendParticles(ParticleTypes.SMOKE,closest.getX()*(1-f)+(pos.getX()+0.5)*f,
                        closest.getY()*(1-f)+pos.getY()*f+1+20*f*(1-f),closest.getZ()*(1-f)+(pos.getZ()+0.5)*f,2,0.06,0.06,0.06,0);
            }
        }
        int hp=Math.max(0,target.getInt("wallHp")-damage(ram,cat)-(ram?4*Realms.tech(a,Science.SIEGE,0):cat?6*Realms.tech(a,Science.SIEGE,1):0));
        target.putInt("wallHp",hp); realms.setDirty();
        level.sendParticles(ParticleTypes.CRIT,pos.getX()+0.5,pos.getY()+1,pos.getZ()+0.5,10,0.35,0.3,0.35,0.1);
        if (hp==0) level.destroyBlock(pos,false);
        return hp==0;
    }
}
