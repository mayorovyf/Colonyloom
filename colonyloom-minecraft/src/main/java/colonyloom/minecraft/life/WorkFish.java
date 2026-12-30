package colonyloom.minecraft.life;

import colonyloom.core.colony.Territory;
import colonyloom.core.colony.WorldPosition;
import colonyloom.core.life.RichText;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.minecraft.life.ColonyJobs.Reach;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

final class WorkFish extends WorkRole {
    static final int teen_pro_YT_PLAN = 0, teen_pro_YT_FISH = 1, teen_pro_YT_CARRY = 2;
    static final int teen_pro_YT_RADIUS = 16;
    static final int teen_pro_YT_SCAN = 96;
    static final int teen_pro_YT_STOCK = 64;
    static final int teen_pro_YT_CARRY_AT = 24;
    static final int teen_pro_YT_WATER = 8;
    static final int teen_pro_YT_WAIT = 600;
    static final double teen_pro_YT_REACH = 1.4D;
    static final List<int[]> teen_pro_YT_NEAR = near();
    static final Predicate<ItemStack> teen_pro_YT_FISHES = stack -> stack.is(ItemTags.FISHES);

    record Spot(BlockPos water, BlockPos shore) {}

    @Override String activity() { return LifeIds.teen_pro_YT_WORK_FISH; }

    private static List<int[]> near() {
        List<int[]> near = new ArrayList<>();
        for (int[] offset : teen_pro_YT_OFFSETS) if (offset[0] * offset[0] + offset[1] * offset[1] <= teen_pro_YT_RADIUS * teen_pro_YT_RADIUS) near.add(offset);
        return List.copyOf(near);
    }

    @Override void act(WorkContext context) {
        switch (context.shift().step()) {
            case teen_pro_YT_FISH -> fish(context);
            case teen_pro_YT_CARRY -> carry(context);
            default -> plan(context);
        }
    }

    private void plan(WorkContext context) {
        List<Store> bag = context.bag();
        int caught = ColonyStock.count(bag, teen_pro_YT_FISHES);
        if (!roomy(bag) || caught >= teen_pro_YT_CARRY_AT) {
            context.shift().step(teen_pro_YT_CARRY);
            carry(context);
            return;
        }
        if (tool(context, Items.FISHING_ROD).isEmpty()) {
            rest(context, RichText.key("screen.colonyloom.work.no_rod"));
            context.complain(RichText.key("colonyloom.speech.work_no_rod"));
            return;
        }
        int stock = ColonyStock.count(context.own(), teen_pro_YT_FISHES) + ColonyStock.count(context.depot(), teen_pro_YT_FISHES) + caught;
        if (stock >= teen_pro_YT_STOCK) {
            if (ColonyStock.count(bag, stack -> !stack.isEmpty()) > 0) {
                context.shift().step(teen_pro_YT_CARRY);
                carry(context);
                return;
            }
            rest(context, RichText.key("screen.colonyloom.work.fish_stocked"));
            return;
        }
        Spot spot = context.shift().task() instanceof Spot known && valid(context.level(), known) ? known : null;
        if (spot == null) {
            spot = search(context);
            if (spot == null) {
                if (context.shift().cursor() == 0) {
                    rest(context, RichText.key("screen.colonyloom.work.no_water"));
                    context.complain(RichText.key("colonyloom.speech.work_no_water"));
                } else {
                    context.busy(RichText.key("screen.colonyloom.work.searching_water"));
                    context.pause(10);
                }
                return;
            }
        }
        context.shift().task(spot);
        context.shift().timer(0);
        context.shift().step(teen_pro_YT_FISH);
        fish(context);
    }

    private static boolean valid(ServerLevel level, Spot spot) {
        if (!level.isLoaded(spot.water()) || !level.isLoaded(spot.shore())) return false;
        FluidState fluid = level.getFluidState(spot.water());
        return fluid.is(FluidTags.WATER) && fluid.isSource() && ColonyJobs.walkable(level, spot.shore());
    }

    private Spot search(WorkContext context) {
        ServerLevel level = context.level();
        BlockPos hut = context.hut();
        Territory territory = context.service().territory(context.post().colony());
        String dimension = level.dimension().location().toString();
        for (int scanned = 0; scanned < teen_pro_YT_SCAN; scanned++) {
            int index = context.shift().cursor();
            if (index >= teen_pro_YT_NEAR.size()) {
                context.shift().cursor(0);
                return null;
            }
            context.shift().cursor(index + 1);
            int[] offset = teen_pro_YT_NEAR.get(index);
            int x = hut.getX() + offset[0], z = hut.getZ() + offset[1];
            if (!level.isLoaded(new BlockPos(x, hut.getY(), z)) || territory == null || !territory.contains(new WorldPosition(dimension, x, hut.getY(), z))) continue;
            BlockPos water = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
            FluidState fluid = level.getFluidState(water);
            if (!fluid.is(FluidTags.WATER) || !fluid.isSource() || !level.getBlockState(water.above()).isAir() || context.shift().avoided(water)) continue;
            if (wide(level, water) < teen_pro_YT_WATER) continue;
            for (Direction side : ColonySites.teen_pro_YT_HORIZONTAL) {
                BlockPos shore = water.relative(side).above();
                if (ColonyJobs.walkable(level, shore)) return new Spot(water.immutable(), shore.immutable());
            }
        }
        return null;
    }

    private static int wide(ServerLevel level, BlockPos water) {
        int count = 0;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            FluidState fluid = level.getFluidState(water.offset(dx, 0, dz));
            if (fluid.is(FluidTags.WATER) && fluid.isSource()) count++;
        }
        return count;
    }

    private void fish(WorkContext context) {
        if (!(context.shift().task() instanceof Spot spot) || !valid(context.level(), spot)) {
            context.shift().task(null);
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        Reach reach = context.reach(spot.shore(), teen_pro_YT_REACH);
        if (reach == Reach.MOVING) {
            context.busy(RichText.key("screen.colonyloom.work.going_to_water"));
            return;
        }
        if (reach == Reach.FAR) {
            context.shift().avoid(spot.water());
            context.shift().task(null);
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        ServerLevel level = context.level();
        ItemStack rod = tool(context, Items.FISHING_ROD);
        if (rod.isEmpty()) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        context.busy(RichText.key("screen.colonyloom.work.fishing"));
        context.look(spot.water());
        if (context.shift().timer() == 0) {
            context.swing(spot.water());
            level.playSound(null, context.body().blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.NEUTRAL, 0.5F, 0.4F + context.random().nextFloat() * 0.4F);
            int wait = context.pace(Skill.FARMING, teen_pro_YT_WAIT) + context.random().nextInt(301) - 150;
            context.shift().timer(context.tick() + Math.max(100, wait));
            context.pause(20);
            return;
        }
        if (context.tick() < context.shift().timer()) {
            context.pause(20);
            return;
        }
        Vec3 at = Vec3.atCenterOf(spot.water());
        LootTable table = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING);
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, at)
                .withParameter(LootContextParams.TOOL, rod)
                .withLuck(0.0F)
                .create(LootContextParamSets.FISHING);
        var caught=table.getRandomItems(params);
        for (ItemStack catchItem:caught) {
            if (catchItem.is(net.minecraft.tags.ItemTags.FISHES) && context.extraYield())
                context.collect(catchItem.copyWithCount(1));
            context.collect(catchItem);
        }
        if (!caught.isEmpty()) context.produced();
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.5D, at.z, 12, 0.3D, 0.0D, 0.3D, 0.1D);
        level.playSound(null, spot.water(), SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.6F, 1.0F);
        context.swing(spot.water());
        wear(rod);
        context.learn(Skill.FARMING, 2);
        context.shift().timer(0);
        context.shift().step(teen_pro_YT_PLAN);
        context.pause(20);
    }

    private void carry(WorkContext context) {
        Drop drop = deliver(context, stack -> !stack.isEmpty());
        if (drop == Drop.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        if (drop == Drop.FULL) full(context);
        else context.pause(10);
    }

    @Override void describe(ColonyBlockKind kind, List<Line> lines) {
        lines.add(new Line(RichText.key("screen.colonyloom.work.hint.fish"), "", -1));
    }
}
