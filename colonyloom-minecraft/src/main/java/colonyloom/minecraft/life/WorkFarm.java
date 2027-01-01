package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.minecraft.life.ColonyJobs.Reach;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

final class WorkFarm extends WorkRole {
    static final int teen_pro_YT_PLAN = 0, teen_pro_YT_TEND = 1, teen_pro_YT_FETCH = 2, teen_pro_YT_CARRY = 3;
    static final int teen_pro_YT_SEEDS = 32;
    static final int teen_pro_YT_CARRY_AT = 48;
    static final double teen_pro_YT_REACH = 1.9D;

    enum Task { HARVEST, PLANT, TILL, FEED }

    record Cell(BlockPos pos, int column, Task task) {}

    @Override String activity() { return LifeIds.teen_pro_YT_WORK_FARM; }

    static boolean seed(ItemStack stack) { return !stack.isEmpty() && stack.getItem() instanceof BlockItem item && item.getBlock() instanceof CropBlock; }

    @Override void act(WorkContext context) {
        List<int[]> field = context.post().kind().plan().open();
        if (field.isEmpty()) {
            rest(context, RichText.key("screen.colonyloom.work.no_field"));
            return;
        }
        switch (context.shift().step()) {
            case teen_pro_YT_TEND -> tend(context);
            case teen_pro_YT_FETCH -> fetch(context);
            case teen_pro_YT_CARRY -> carry(context);
            default -> plan(context, field);
        }
    }

    private void plan(WorkContext context, List<int[]> field) {
        List<Store> bag = context.bag();
        int harvest = ColonyStock.count(bag, stack -> !seed(stack));
        if (harvest >= teen_pro_YT_CARRY_AT || !roomy(bag)) {
            context.shift().step(teen_pro_YT_CARRY);
            carry(context);
            return;
        }
        boolean seeds = !ColonyStock.find(context.stock(), WorkFarm::seed).isEmpty();
        boolean meal = !ColonyStock.find(context.own(), stack -> stack.is(Items.BONE_MEAL)).isEmpty();
        boolean wanting = false;
        int size = field.size(), start = context.shift().cursor();
        for (int step = 0; step < size; step++) {
            int index = Math.floorMod(start + step, size);
            int[] local = field.get(index);
            BlockPos pos = context.world(local[0], 0, local[1]);
            if (!context.level().isLoaded(pos) || context.shift().avoided(pos)) continue;
            if (context.post().kind()==ColonyBlockKind.PLANTATION && context.level().getBlockState(pos).is(Blocks.SUGAR_CANE)
                    && context.level().getBlockState(pos.above()).is(Blocks.SUGAR_CANE)) {
                BlockPos top=context.level().getBlockState(pos.above(2)).is(Blocks.SUGAR_CANE)?pos.above(2):pos.above();
                var reach=context.reach(top,3);
                if (reach==Reach.MOVING) {context.shift().cursor(index);context.busy("Срезаю тростник");context.pause(10);return;}
                if (reach==Reach.FAR || top.distToCenterSqr(context.body().position())>16
                        || !ResidentRoute.clear(context.body(),top,context.body().getEyePosition())) continue;
                if (context.level().destroyBlock(top,false,context.body())) {
                    context.collect(new ItemStack(Items.SUGAR_CANE));
                    context.swing(top);context.produced();context.learn(Skill.FARMING);context.pause(40);
                    return;
                }
            }
            Task task = task(context.level(), pos, meal);
            if (task == null) continue;
            if ((task == Task.PLANT || task == Task.TILL) && !seeds) {
                wanting = true;
                continue;
            }
            context.shift().cursor(index + 1);
            context.shift().task(new Cell(pos.immutable(), local[0], task));
            context.shift().step(teen_pro_YT_TEND);
            tend(context);
            return;
        }
        if (wanting && context.depotDoor() != null && !ColonyStock.find(context.depot(), WorkFarm::seed).isEmpty()) {
            context.shift().step(teen_pro_YT_FETCH);
            fetch(context);
            return;
        }
        if (harvest > 0 && context.depotDoor() != null) {
            context.shift().step(teen_pro_YT_CARRY);
            carry(context);
            return;
        }
        if (wanting) {
            rest(context, RichText.key("screen.colonyloom.work.no_seeds"));
            context.complain(RichText.key("colonyloom.speech.work_no_seeds"));
            return;
        }
        rest(context, RichText.key("screen.colonyloom.work.growing"));
    }

    static Task task(ServerLevel level, BlockPos pos, boolean meal) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CropBlock crop) {
            if (crop.isMaxAge(state)) return Task.HARVEST;
            return meal && crop.isValidBonemealTarget(level, pos, state) ? Task.FEED : null;
        }
        if (!state.isAir() && !weed(state)) return null;
        BlockState ground = level.getBlockState(pos.below());
        if (ground.is(Blocks.FARMLAND)) return Task.PLANT;
        if (ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.DIRT) || ground.is(Blocks.DIRT_PATH)) return Task.TILL;
        return null;
    }

    static boolean weed(BlockState state) {
        if (!state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
        return state.canBeReplaced() || state.is(BlockTags.SMALL_FLOWERS);
    }

    private void tend(WorkContext context) {
        if (!(context.shift().task() instanceof Cell cell)) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        ServerLevel level = context.level();
        context.busy(RichText.key(switch (cell.task()) {
            case HARVEST -> "screen.colonyloom.work.harvesting";
            case PLANT -> "screen.colonyloom.work.planting";
            case TILL -> "screen.colonyloom.work.tilling";
            case FEED -> "screen.colonyloom.work.fertilizing";
        }));
        Reach reach = context.reach(cell.pos(), teen_pro_YT_REACH);
        if (reach == Reach.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        context.shift().task(null);
        if (reach == Reach.FAR) {
            context.shift().avoid(cell.pos());
            return;
        }
        boolean meal = !ColonyStock.find(context.own(), stack -> stack.is(Items.BONE_MEAL)).isEmpty();
        Task now = task(level, cell.pos(), meal);
        if (now != cell.task()) return;
        ItemStack hoe = tool(context, ItemTags.HOES);
        if (now==Task.TILL && hoe.isEmpty()) {
            String message=RichText.literal("Для вспашки нужна мотыга");
            context.idle(message);context.complain(message);context.pause(100);return;
        }
        switch (now) {
            case HARVEST -> harvest(context, cell.pos(), hoe);
            case PLANT -> plant(context, cell);
            case TILL -> {
                clear(context, cell.pos());
                level.setBlock(cell.pos().below(), Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_ALL);
                level.playSound(null, cell.pos(), SoundEvents.HOE_TILL, SoundSource.BLOCKS, 1.0F, 1.0F);
                wear(hoe);
                plant(context, cell);
            }
            case FEED -> {
                BlockState state = level.getBlockState(cell.pos());
                if (state.getBlock() instanceof CropBlock crop && !ColonyStock.takeOne(context.own(), stack -> stack.is(Items.BONE_MEAL)).isEmpty()) {
                    crop.performBonemeal(level, level.getRandom(), cell.pos(), state);
                    level.levelEvent(1505, cell.pos(), 15);
                }
            }
        }
        context.swing(cell.pos());
        context.learn(Skill.FARMING);
        context.pause(context.pace(Skill.FARMING, hoe.isEmpty() ? 30 : 15));
    }

    private static void harvest(WorkContext context, BlockPos pos, ItemStack hoe) {
        ServerLevel level = context.level();
        BlockState state = level.getBlockState(pos);
        Block crop = state.getBlock();
        List<ItemStack> drops = new ArrayList<>(Block.getDrops(state, level, pos, null, context.body(), hoe.isEmpty() ? ItemStack.EMPTY : hoe));
        if (!level.destroyBlock(pos, false, context.body())) return;
        boolean replanted = false;
        for (ItemStack drop : drops) {
            if (replanted || drop.isEmpty() || !(drop.getItem() instanceof BlockItem item) || item.getBlock() != crop) continue;
            BlockState young = crop.defaultBlockState();
            if (!level.isEmptyBlock(pos) || !young.canSurvive(level, pos)) break;
            if (!level.setBlock(pos, young, Block.UPDATE_ALL)) break;
            drop.shrink(1);
            replanted = true;
        }
        for (var drop:drops) {
            if (drop.isEmpty() || !(drop.is(Items.WHEAT) || drop.is(Items.CARROT) || drop.is(Items.POTATO)
                    || drop.is(Items.BEETROOT) || drop.is(Items.NETHER_WART))) continue;
            if (context.extraYield()) context.collect(drop.copyWithCount(1));
            break;
        }
        for (ItemStack drop : drops) context.collect(drop);
        if (!drops.isEmpty()) context.produced();
    }

    private static void plant(WorkContext context, Cell cell) {
        ServerLevel level = context.level();
        List<Store> stock = context.stock();
        List<Item> kinds = kinds(stock);
        if (kinds.isEmpty()) return;
        Item wanted = kinds.get(Math.floorMod(cell.column(), kinds.size()));
        ItemStack seed = ColonyStock.takeOne(stock, stack -> stack.is(wanted));
        if (seed.isEmpty()) seed = ColonyStock.takeOne(stock, WorkFarm::seed);
        if (seed.isEmpty() || !(seed.getItem() instanceof BlockItem item)) return;
        clear(context, cell.pos());
        BlockState young = item.getBlock().defaultBlockState();
        if (!level.isEmptyBlock(cell.pos()) || !young.canSurvive(level, cell.pos())) {
            context.collect(seed);
            context.shift().avoid(cell.pos());
            return;
        }
        if (!level.setBlock(cell.pos(), young, Block.UPDATE_ALL)) { context.collect(seed); return; }
        level.playSound(null, cell.pos(), SoundEvents.CROP_PLANTED, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    private static void clear(WorkContext context, BlockPos pos) {
        ServerLevel level = context.level();
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !weed(state)) return;
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, context.body(), ItemStack.EMPTY);
        level.destroyBlock(pos, false, context.body());
        for (ItemStack drop : drops) context.collect(drop.copy());
    }

    private static List<Item> kinds(List<Store> stores) {
        List<Item> kinds = new ArrayList<>();
        for (Store store : stores) {
            for (int slot = store.from(); slot < store.to(); slot++) {
                ItemStack stack = store.container().getItem(slot);
                if (seed(stack) && !kinds.contains(stack.getItem())) kinds.add(stack.getItem());
            }
        }
        kinds.sort(Comparator.comparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()));
        return kinds;
    }

    private void fetch(WorkContext context) {
        Reach reach = visit(context, RichText.key("screen.colonyloom.work.fetching_seeds"));
        if (reach == Reach.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        if (reach == Reach.FAR) {
            rest(context, RichText.key("screen.colonyloom.work.no_path"));
            return;
        }
        int have = ColonyStock.count(context.stock(), WorkFarm::seed);
        if (have < teen_pro_YT_SEEDS && ColonyStock.move(context.depot(), context.bag(), WorkFarm::seed, teen_pro_YT_SEEDS - have) == 0) {
            rest(context, RichText.key("screen.colonyloom.work.no_seeds"));
            return;
        }
        context.pause(10);
    }

    private void carry(WorkContext context) {
        Predicate<ItemStack> all = stack -> !stack.isEmpty();
        Drop drop = deliver(context, all, WorkFarm::seed, teen_pro_YT_SEEDS);
        if (drop == Drop.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        if (drop == Drop.FULL) full(context);
        else context.pause(10);
    }

    @Override void describe(ColonyBlockKind kind, List<Line> lines) {
        lines.add(new Line(RichText.key("screen.colonyloom.work.hint.farm"), "", -1));
    }
}
