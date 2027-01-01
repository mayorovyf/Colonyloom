package colonyloom.minecraft.life;

import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.RichText;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.minecraft.life.block.*;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Bounded, opt-in surface excavation. No virtual ore or offscreen block changes. */
final class WorkMine extends WorkRole {
    static boolean supports(ColonyBlockKind k) { return k==ColonyBlockKind.MINER || k==ColonyBlockKind.QUARRY || k==ColonyBlockKind.NETHER_WORKER; }
    static int depth(int level) { return Math.clamp(level+1,2,4); }
    static BlockPos center(ColonyBlockEntity hut) {
        return hut.origin().relative(hut.getBlockState().getValue(ColonyBlock.teen_pro_YT_FACING),7);
    }
    static BlockPos cell(BlockPos center,int i) {
        return center.offset(i%5-2,-1-i/25,i/5%5-2);
    }
    @Override String activity() { return LifeIds.teen_pro_YT_WORK_POST; }
    @Override void describe(ColonyBlockKind k,List<Line> lines) {
        lines.add(new Line("Для добычи","Положите в сундук лопату и кирку. Рабочий обходит постройки и воду.",-1));
    }

    private boolean permitted(WorkContext c,BlockPos p) {
        var world=c.level();
        var area=c.service().territory(c.post().colony());
        if (area==null || !area.contains(new WorldPosition(world.dimension().location().toString(),p.getX(),p.getY(),p.getZ()))
                || !world.isLoaded(p) || c.jobs().claimed(world,p) || c.body().blockPosition().below().equals(p)
                || !world.getBlockState(p.above()).isAir() || world.getBlockEntity(p)!=null) return false;
        var s=world.getBlockState(p);
        boolean nether=c.post().kind()==ColonyBlockKind.NETHER_WORKER;
        if (nether && world.dimension()!=net.minecraft.world.level.Level.NETHER) return false;
        if (!(nether?netherRock(s):natural(s)) || s.getDestroySpeed(world,p)<0 || !s.getFluidState().isEmpty()) return false;
        for (Direction side:Direction.values()) {
            var n=p.relative(side);
            if (!world.isLoaded(n) || !world.getFluidState(n).isEmpty() || world.getBlockEntity(n)!=null) return false;
        }
        return world.getBlockState(p.below()).isFaceSturdy(world,p.below(),Direction.UP)
                && world.getEntities(null,new net.minecraft.world.phys.AABB(p.above())).isEmpty();
    }

    static boolean netherRock(BlockState s) {
        return s.is(Blocks.NETHERRACK) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.BASALT) || s.is(Blocks.NETHER_GOLD_ORE)
                || s.is(Blocks.NETHER_QUARTZ_ORE) || s.is(Blocks.SOUL_SAND) || s.is(Blocks.ANCIENT_DEBRIS);
    }
    static boolean natural(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.COAL_ORES) || s.is(BlockTags.IRON_ORES)
                || s.is(BlockTags.COPPER_ORES) || s.is(BlockTags.GOLD_ORES) || s.is(BlockTags.REDSTONE_ORES)
                || s.is(BlockTags.LAPIS_ORES) || s.is(BlockTags.DIAMOND_ORES) || s.is(BlockTags.EMERALD_ORES)
                || s.is(Blocks.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.GRAVEL) || s.is(Blocks.SAND) || s.is(Blocks.CLAY);
    }
    @Override void act(WorkContext c) {
        if (!c.building().excavation()) { rest(c,RichText.literal("Добыча остановлена")); return; }
        var sh=c.shift();
        int load=ColonyStock.count(c.bag(),s->true);
        if (load>=12 || load>0 && sh.step()==1) {
            sh.step(1);
            var outcome=deliver(c,s->true);
            if (outcome==Drop.FULL) full(c);
            if (outcome==Drop.DONE) sh.step(0);
            c.pause(10);return;
        }
        var center=center(c.building());
        int count=25*depth(c.building().tier());
        for (int j=0;j<8;j++) {
            int cursor=sh.cursor()%count;
            var target=cell(center,cursor);
            if (!permitted(c,target) || sh.avoided(target)) {
                sh.cursor((cursor+1)%count);
                if (cursor==count-1) {
                    if (load>0) sh.step(1);
                    else c.idle(RichText.literal("Нет доступной породы"));
                    c.pause(60);return;
                }
                continue;
            }
            var block=c.level().getBlockState(target);
            boolean dig=block.is(BlockTags.MINEABLE_WITH_SHOVEL);
            var tool=tool(c,s->s.is(dig?ItemTags.SHOVELS:ItemTags.PICKAXES)
                    && (!block.requiresCorrectToolForDrops() || s.isCorrectToolForDrops(block)));
            if (tool.isEmpty()) {
                var message=RichText.literal(dig?"Нужна лопата":"Нужна подходящая кирка");
                c.idle(message);c.complain(message);return;
            }
            var reached=c.reach(target,3);
            c.busy(RichText.literal("Разработка участка"));
            if (reached==ColonyJobs.Reach.MOVING) {c.pause(10);return;}
            sh.cursor((cursor+1)%count);
            if (reached==ColonyJobs.Reach.FAR || target.distToCenterSqr(c.body().getX(),c.body().getY(),c.body().getZ())>16
                    || !ResidentRoute.clear(c.body(),target,c.body().getEyePosition())) {
                sh.avoid(target);c.pause(10);return;
            }
            var drops=Block.getDrops(block,c.level(),target,null,c.body(),tool);
            if (c.level().destroyBlock(target,false,c.body())) {
                drops.forEach(c::collect);
                wear(tool); c.swing(target); c.learn(Skill.ATHLETICS);
            }
            c.pause(c.pace(Skill.ATHLETICS,dig?25:50));return;
        }
        c.pause(10);
    }
}
