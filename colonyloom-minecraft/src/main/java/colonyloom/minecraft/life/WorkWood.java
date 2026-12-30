package colonyloom.minecraft.life;

import colonyloom.core.colony.Territory;
import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.RichText;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.minecraft.life.ColonyJobs.Reach;
import colonyloom.minecraft.life.ColonyJobs.Stump;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

final class WorkWood extends WorkRole {
    static final int teen_pro_YT_PLAN = 0, teen_pro_YT_FELL = 1, teen_pro_YT_VISIT = 2, teen_pro_YT_CARRY = 3;
    static final int teen_pro_YT_SCAN = 128;
    static final int teen_pro_YT_LOGS = 96;
    static final int teen_pro_YT_TRUNK = 32;
    static final int teen_pro_YT_SPREAD = 6;
    static final int teen_pro_YT_STOCK = 192;
    static final int teen_pro_YT_CARRY_AT = 48;
    static final int teen_pro_YT_SAPLINGS = 8;
    static final int teen_pro_YT_VISIT_AFTER = 1_200;
    static final int teen_pro_YT_REVISIT = 2_400;
    static final int teen_pro_YT_STUMPS = 8;
    static final int teen_pro_YT_PICKUP = 24;
    static final double teen_pro_YT_REACH = 3.0D;
    static final Predicate<ItemStack> teen_pro_YT_LOG = stack -> stack.is(ItemTags.LOGS);

    record Tree(BlockPos base, List<BlockPos> roots, Item sapling) {}

    record Found(BlockPos base, boolean swept) {}

    @Override String activity() { return LifeIds.teen_pro_YT_WORK_WOOD; }

    static boolean sapling(ItemStack stack) { return !stack.isEmpty() && stack.is(ItemTags.SAPLINGS) && stack.getItem() instanceof BlockItem; }

    @Override void act(WorkContext context) {
        switch (context.shift().step()) {
            case teen_pro_YT_FELL -> fell(context);
            case teen_pro_YT_VISIT -> visit(context);
            case teen_pro_YT_CARRY -> carry(context);
            default -> plan(context);
        }
    }

    private void plan(WorkContext context) {
        List<Store> bag = context.bag();
        int carried = ColonyStock.count(bag, teen_pro_YT_LOG);
        if (!roomy(bag) || carried >= teen_pro_YT_CARRY_AT) {
            context.shift().step(teen_pro_YT_CARRY);
            carry(context);
            return;
        }
        for (Stump stump : context.shift().stumps()) {
            if (context.tick() < stump.due()) continue;
            context.shift().stumps().remove(stump);
            context.shift().task(stump);
            context.shift().step(teen_pro_YT_VISIT);
            visit(context);
            return;
        }
        int stock = ColonyStock.count(context.own(), teen_pro_YT_LOG) + ColonyStock.count(context.depot(), teen_pro_YT_LOG) + carried;
        if (stock >= teen_pro_YT_STOCK) {
            if (carried > 0) {
                context.shift().step(teen_pro_YT_CARRY);
                carry(context);
                return;
            }
            rest(context, RichText.key("screen.colonyloom.work.logs_stocked"));
            return;
        }
        Found found = search(context);
        if (found.base() != null) {
            List<BlockPos> logs = tree(context, found.base());
            if (logs.size() < 3) {
                context.shift().avoid(found.base());
                context.pause(10);
                return;
            }
            List<BlockPos> roots = new ArrayList<>();
            for (BlockPos log : logs) if (log.getY() == found.base().getY() && roots.size() < 4) roots.add(log);
            context.shift().queue().clear();
            context.shift().queue().addAll(logs);
            context.shift().task(new Tree(found.base(), roots, sapling(context.level().getBlockState(found.base()).getBlock())));
            context.shift().step(teen_pro_YT_FELL);
            fell(context);
            return;
        }
        if (!found.swept()) {
            context.busy(RichText.key("screen.colonyloom.work.searching_trees"));
            context.pause(10);
            return;
        }
        if (ColonyStock.count(bag, stack -> !stack.isEmpty()) > 0 && context.depotDoor() != null) {
            context.shift().step(teen_pro_YT_CARRY);
            carry(context);
            return;
        }
        rest(context, RichText.key("screen.colonyloom.work.no_trees"));
        context.complain(RichText.key("colonyloom.speech.work_no_trees"));
    }

    private Found search(WorkContext context) {
        ServerLevel level = context.level();
        BlockPos hut = context.hut();
        Territory territory = context.service().territory(context.post().colony());
        String dimension = level.dimension().location().toString();
        for (int scanned = 0; scanned < teen_pro_YT_SCAN; scanned++) {
            int index = context.shift().cursor();
            if (index >= teen_pro_YT_OFFSETS.size()) {
                context.shift().cursor(0);
                return new Found(null, true);
            }
            context.shift().cursor(index + 1);
            int[] offset = teen_pro_YT_OFFSETS.get(index);
            int x = hut.getX() + offset[0], z = hut.getZ() + offset[1];
            BlockPos column = new BlockPos(x, hut.getY(), z);
            if (!level.isLoaded(column) || territory == null || !territory.contains(new WorldPosition(dimension, x, hut.getY(), z))) continue;
            if (context.jobs().claimed(level, column)) continue;
            BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
            BlockState state = level.getBlockState(top);
            if (!state.is(BlockTags.LOGS)) continue;
            BlockPos base = top;
            for (int height = 0; height < teen_pro_YT_TRUNK && level.getBlockState(base.below()).is(state.getBlock()); height++) base = base.below();
            if (top.getY() - base.getY() < 2 || !level.getBlockState(base.below()).is(BlockTags.DIRT) || context.shift().avoided(base)) continue;
            if (!wild(level, top)) continue;
            return new Found(base.immutable(), false);
        }
        return new Found(null, false);
    }

    private static boolean wild(ServerLevel level, BlockPos top) {
        for (int dy = -1; dy <= 3; dy++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            BlockState state = level.getBlockState(top.offset(dx, dy, dz));
            if (state.getBlock() instanceof LeavesBlock && state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT)) return true;
        }
        return false;
    }

    private static List<BlockPos> tree(WorkContext context, BlockPos base) {
        ServerLevel level = context.level();
        Block species = level.getBlockState(base).getBlock();
        List<BlockPos> logs = new ArrayList<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        open.add(base);
        seen.add(base.asLong());
        while (!open.isEmpty() && logs.size() < teen_pro_YT_LOGS) {
            BlockPos pos = open.poll();
            if (!level.isLoaded(pos) || !level.getBlockState(pos).is(species) || context.jobs().claimed(level, pos)) continue;
            logs.add(pos);
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                BlockPos next = pos.offset(dx, dy, dz);
                if (next.getY() < base.getY() || next.getY() > base.getY() + teen_pro_YT_TRUNK) continue;
                if (Math.abs(next.getX() - base.getX()) > teen_pro_YT_SPREAD || Math.abs(next.getZ() - base.getZ()) > teen_pro_YT_SPREAD) continue;
                if (seen.add(next.asLong())) open.add(next);
            }
        }
        logs.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()).thenComparingInt(pos -> pos.distManhattan(base)));
        return logs;
    }

    static Item sapling(Block log) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(log);
        String path = key.getPath();
        for (String suffix : List.of("_log", "_wood", "_stem")) {
            if (!path.endsWith(suffix)) continue;
            path = path.substring(0, path.length() - suffix.length());
            break;
        }
        for (String tail : List.of("_sapling", "_propagule")) {
            ResourceLocation id = ResourceLocation.tryBuild(key.getNamespace(), path + tail);
            if (id == null) continue;
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR) return item;
        }
        return null;
    }

    private void fell(WorkContext context) {
        if (!(context.shift().task() instanceof Tree tree)) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        if (context.shift().queue().isEmpty()) {
            finish(context, tree);
            return;
        }
        context.busy(RichText.key("screen.colonyloom.work.felling"));
        Reach reach = context.reach(tree.base(), teen_pro_YT_REACH);
        if (reach == Reach.MOVING) return;
        if (reach == Reach.FAR) {
            context.shift().avoid(tree.base());
            context.shift().queue().clear();
            context.shift().task(null);
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        if (!roomy(context.bag())) {
            context.shift().step(teen_pro_YT_CARRY);
            return;
        }
        ServerLevel level = context.level();
        BlockPos log = context.shift().queue().pollFirst();
        BlockState state = level.getBlockState(log);
        if (!level.isLoaded(log) || !state.is(BlockTags.LOGS)) {
            context.pause(1);
            return;
        }
        ItemStack axe = tool(context, ItemTags.AXES);
        if (axe.isEmpty()) {
            context.shift().queue().addFirst(log);
            String message=RichText.literal("Нужен топор по уровню лесопилки");
            context.idle(message);
            context.complain(message);
            context.pause(100);
            return;
        }
        List<ItemStack> drops = Block.getDrops(state, level, log, null, context.body(), axe.isEmpty() ? ItemStack.EMPTY : axe);
        if (!level.destroyBlock(log, false, context.body())) { context.shift().avoid(log); return; }
        for (ItemStack drop : drops) context.collect(drop.copy());
        for (var drop:drops) if (drop.is(net.minecraft.tags.ItemTags.LOGS)) {
            if (context.extraYield()) context.collect(drop.copyWithCount(1));
            context.produced();
            break;
        }
        wear(axe);
        context.swing(log);
        context.learn(Skill.ATHLETICS);
        context.pause(context.pace(Skill.ATHLETICS, axe.isEmpty() ? 30 : 15));
    }

    private void finish(WorkContext context, Tree tree) {
        replant(context, tree.roots(), tree.sapling());
        List<Stump> stumps = context.shift().stumps();
        if (stumps.size() >= teen_pro_YT_STUMPS) stumps.removeFirst();
        stumps.add(new Stump(tree.roots(), context.tick() + teen_pro_YT_VISIT_AFTER, 2, tree.sapling()));
        context.shift().task(null);
        context.shift().step(teen_pro_YT_PLAN);
        context.pause(10);
    }

    private static void replant(WorkContext context, List<BlockPos> roots, Item preferred) {
        ServerLevel level = context.level();
        List<Store> stock = context.stock();
        for (BlockPos root : roots) {
            if (!level.isLoaded(root) || !level.isEmptyBlock(root)) continue;
            ItemStack sapling = preferred == null ? ItemStack.EMPTY : ColonyStock.takeOne(stock, stack -> stack.is(preferred) && stack.getItem() instanceof BlockItem);
            if (sapling.isEmpty()) sapling = ColonyStock.takeOne(stock, WorkWood::sapling);
            if (sapling.isEmpty() || !(sapling.getItem() instanceof BlockItem item)) return;
            BlockState young = item.getBlock().defaultBlockState();
            if (!young.canSurvive(level, root)) {
                context.collect(sapling);
                continue;
            }
            level.setBlock(root, young, Block.UPDATE_ALL);
            level.playSound(null, root, SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 1.0F, 0.9F);
            context.learn(Skill.FARMING);
        }
    }

    private void visit(WorkContext context) {
        if (!(context.shift().task() instanceof Stump stump) || stump.roots().isEmpty()) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        BlockPos root = stump.roots().getFirst();
        context.busy(RichText.key("screen.colonyloom.work.collecting"));
        Reach reach = context.reach(root, teen_pro_YT_REACH);
        if (reach == Reach.MOVING) return;
        context.shift().task(null);
        context.shift().step(teen_pro_YT_PLAN);
        if (reach == Reach.FAR) return;
        pickUp(context, new AABB(root).inflate(7.0D, 6.0D, 7.0D));
        replant(context, stump.roots(), stump.sapling());
        if (stump.visits() > 1 && context.shift().stumps().size() < teen_pro_YT_STUMPS)
            context.shift().stumps().add(new Stump(stump.roots(), context.tick() + teen_pro_YT_REVISIT, stump.visits() - 1, stump.sapling()));
        context.pause(20);
    }

    static int pickUp(WorkContext context, AABB area) {
        List<Store> bag = context.bag();
        int taken = 0;
        for (ItemEntity item : context.level().getEntitiesOfClass(ItemEntity.class, area, entity -> entity.isAlive() && !entity.getItem().isEmpty())) {
            if (taken >= teen_pro_YT_PICKUP || !roomy(bag) && ColonyStock.room(bag, item.getItem()) <= 0) break;
            ItemStack rest = ColonyStock.put(bag, item.getItem());
            if (rest.getCount() == item.getItem().getCount()) continue;
            taken++;
            if (rest.isEmpty()) item.discard();
            else item.setItem(rest);
        }
        return taken;
    }

    private void carry(WorkContext context) {
        Drop drop = deliver(context, stack -> !stack.isEmpty(), WorkWood::sapling, teen_pro_YT_SAPLINGS);
        if (drop == Drop.MOVING) return;
        boolean felling = context.shift().task() instanceof Tree && !context.shift().queue().isEmpty();
        context.shift().step(felling && drop == Drop.DONE ? teen_pro_YT_FELL : teen_pro_YT_PLAN);
        if (drop == Drop.FULL) full(context);
        else context.pause(10);
    }

    @Override void describe(ColonyBlockKind kind, List<Line> lines) {
        lines.add(new Line(RichText.key("screen.colonyloom.work.hint.wood"), "", -1));
    }
}
