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

import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.CampfireBlock;

final class WorkField extends WorkRole {
    @Override String activity() { return LifeIds.teen_pro_YT_WORK_POST; }
    @Override void describe(ColonyBlockKind k, List<Line> lines) {
        lines.add(new Line(k==ColonyBlockKind.BEEKEEPER?"Пасека":"Цветник",
            k==ColonyBlockKind.BEEKEEPER?"Поставьте во дворе улей с дымом от костра. Нужны ножницы.":
            "Посадите во дворе маленький цветок. На каждый срез нужна костная мука.",-1));
    }
    @Override void act(WorkContext c) {
        boolean bees=c.post().kind()==ColonyBlockKind.BEEKEEPER;
        java.util.function.Predicate<ItemStack> product=s->bees?s.is(Items.HONEYCOMB) || s.is(Items.HONEY_BOTTLE):s.is(ItemTags.FLOWERS);
        if (ColonyStock.count(c.bag(),product)>0) {
            if (deliver(c,product)==Drop.FULL) full(c);
            c.pause(15);
            return;
        }
        var yard=c.post().kind().plan().open();
        var sh=c.shift();
        String missing=bees?"Жду наполнения улья":"Нужны цветы во дворе";
        for (int i=0;i<yard.size();i++) {
            int index=sh.cursor()%yard.size();
            int[] xy=yard.get(index);
            var p=c.world(xy[0],0,xy[1]);
            sh.cursor((index+1)%yard.size());
            if (!c.level().isLoaded(p) || sh.avoided(p)) continue;
            var state=c.level().getBlockState(p);
            if (bees) {
                if (!(state.getBlock() instanceof BeehiveBlock) || state.getValue(BeehiveBlock.HONEY_LEVEL)<5) continue;
                if (!CampfireBlock.isSmokeyPos(c.level(),p)) { missing="Нужен дым под ульем";continue; }
            } else if (!state.is(BlockTags.SMALL_FLOWERS) || state.is(Blocks.WITHER_ROSE)
                    || state.getBlock().asItem()==Items.AIR || !state.canSurvive(c.level(),p)) continue;
            var reach=c.reach(p,2.5);
            if (reach==ColonyJobs.Reach.MOVING) {
                sh.cursor(index);c.busy(RichText.literal("Иду во двор"));c.pause(10);return;
            }
            if (reach==ColonyJobs.Reach.FAR || p.distToCenterSqr(c.body().position())>16
                    || !ResidentRoute.clear(c.body(),p,c.body().getEyePosition())) {
                sh.avoid(p); missing="Нет пути во двор";continue;
            }
            if (bees) {
                var shears=tool(c,Items.SHEARS);
                boolean bottle=shears.isEmpty() || c.jobs().supply().requested(c,new ItemStack(Items.HONEY_BOTTLE));
                var glass=bottle?ColonyStock.takeOne(c.stock(),s->s.is(Items.GLASS_BOTTLE)):ItemStack.EMPTY;
                if (glass.isEmpty() && shears.isEmpty()) {missing="Нужны ножницы или бутылочка";break;}
                if (!c.level().setBlock(p,state.setValue(BeehiveBlock.HONEY_LEVEL,0),Block.UPDATE_ALL)) {
                    c.collect(glass);
                    continue;
                }
                if (!glass.isEmpty()) c.collect(new ItemStack(Items.HONEY_BOTTLE));
                else {
                    wear(shears);
                    c.collect(new ItemStack(Items.HONEYCOMB,3));
                }
            } else {
                if (ColonyStock.takeOne(c.stock(),s->s.is(Items.BONE_MEAL)).isEmpty()) {
                    missing="В сундуке нет костной муки";break;
                }
                c.collect(new ItemStack(state.getBlock().asItem()));
            }
            c.busy(RichText.literal(bees?"Срезаю соты":"Выращиваю цветы"));
            c.produced();c.learn(Skill.FARMING);c.swing(p);c.pause(c.pace(Skill.FARMING,120));return;
        }
        rest(c,RichText.literal(missing));c.pause(80);
    }
}
