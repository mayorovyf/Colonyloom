package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.core.life.structure.BuildPlan;
import colonyloom.core.life.work.HerdPlan;
import colonyloom.minecraft.life.ColonyJobs.Reach;
import colonyloom.minecraft.life.ColonyStock.Need;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class WorkHerd extends WorkRole {
    static final int teen_pro_YT_PLAN = 0, teen_pro_YT_PICK = 1, teen_pro_YT_SHEAR = 2, teen_pro_YT_MILK = 3, teen_pro_YT_BREED = 4, teen_pro_YT_FETCH = 5,
            teen_pro_YT_CULL = 6, teen_pro_YT_CARRY = 7;
    static final double teen_pro_YT_REACH = 1.6D;
    static final double teen_pro_YT_ARM = 6.0D;
    static final int teen_pro_YT_CARRY_AT = 32;
    static final int teen_pro_YT_FOOD = 8;
    static final int teen_pro_YT_MILK_EVERY = 2_400;
    static final int teen_pro_YT_HERD = 64;
    static final int teen_pro_YT_PICKUP = 16;

    record Pair(UUID first, UUID second) {}

    @Override String activity() { return LifeIds.teen_pro_YT_WORK_HERD; }

    static EntityType<?> type(ColonyBlockKind kind) {
        return switch (kind) {
            case SHEPHERD -> EntityType.SHEEP;
            case STABLE -> EntityType.HORSE;
            case COWBOY -> EntityType.COW;
            case SWINEHERD -> EntityType.PIG;
            case CHICKEN_HERDER -> EntityType.CHICKEN;
            case RABBIT_HUTCH -> EntityType.RABBIT;
            default -> null;
        };
    }

    static Item feed(ColonyBlockKind kind) {
        return switch (kind) {
            case SWINEHERD, RABBIT_HUTCH -> Items.CARROT;
            case STABLE -> Items.GOLDEN_CARROT;
            case CHICKEN_HERDER -> Items.WHEAT_SEEDS;
            default -> Items.WHEAT;
        };
    }

    @Override void act(WorkContext context) {
        EntityType<?> type = type(context.post().kind());
        if (type == null) {
            rest(context, RichText.key("screen.colonyloom.work.off"));
            return;
        }
        switch (context.shift().step()) {
            case teen_pro_YT_PICK -> pick(context);
            case teen_pro_YT_SHEAR -> shear(context);
            case teen_pro_YT_MILK -> milk(context);
            case teen_pro_YT_BREED -> breed(context);
            case teen_pro_YT_FETCH -> fetch(context);
            case teen_pro_YT_CULL -> cull(context);
            case teen_pro_YT_CARRY -> carry(context, type);
            default -> plan(context, type);
        }
    }

    static boolean canCull(EntityType<?> type) { return type!=EntityType.HORSE; }
    private static Predicate<ItemStack> diet(Animal animal) {
        if (animal.getType()==EntityType.HORSE) return s->s.is(Items.GOLDEN_CARROT);
        return animal::isFood;
    }
    private void plan(WorkContext context, EntityType<?> type) {
        List<Store> bag = context.bag();
        List<Animal> herd = herd(context, type);
        Predicate<ItemStack> food = herd.isEmpty() ? stack -> false : diet(herd.getFirst());
        int carried = ColonyStock.count(bag, stack -> !stack.isEmpty() && !food.test(stack));
        if (!roomy(bag) || carried >= teen_pro_YT_CARRY_AT) {
            context.shift().step(teen_pro_YT_CARRY);
            carry(context, type);
            return;
        }
        AABB pen = pen(context);
        List<ItemEntity> items = context.level().getEntitiesOfClass(ItemEntity.class, pen.inflate(1.0D), item -> item.isAlive() && !item.getItem().isEmpty());
        for (ItemEntity item : items) {
            if (context.shift().avoided(item.blockPosition())) continue;
            context.shift().task(item.blockPosition().immutable());
            context.shift().step(teen_pro_YT_PICK);
            pick(context);
            return;
        }
        if (herd.isEmpty()) {
            String animal = RichText.key(type.getDescriptionId());
            rest(context, RichText.of("screen.colonyloom.work.no_animals", animal));
            context.complain(RichText.of("colonyloom.speech.work_no_animals", animal));
            return;
        }
        if (type == EntityType.SHEEP && !tool(context, Items.SHEARS).isEmpty()) {
            for (Animal animal : herd) {
                if (!(animal instanceof Sheep sheep) || !sheep.readyForShearing()) continue;
                context.shift().task(sheep.getUUID());
                context.shift().step(teen_pro_YT_SHEAR);
                shear(context);
                return;
            }
        }
        if (type == EntityType.COW && !ColonyStock.find(context.own(), stack -> stack.is(Items.BUCKET)).isEmpty()) {
            for (Animal animal : herd) {
                if (animal.isBaby() || context.shift().tended(animal.getUUID(), context.tick(), teen_pro_YT_MILK_EVERY)) continue;
                context.shift().task(animal.getUUID());
                context.shift().step(teen_pro_YT_MILK);
                milk(context);
                return;
            }
        }
        int adults = 0, babies = 0;
        List<Animal> ready = new ArrayList<>();
        Animal victim = null;
        for (Animal animal : herd) {
            if (animal.isBaby()) {
                babies++;
                continue;
            }
            adults++;
            if (ready(animal)) ready.add(animal);
            if (!animal.hasCustomName() && !animal.isLeashed() && !animal.isInLove() && (victim == null || animal.tickCount > victim.tickCount)) victim = animal;
        }
        int cap = HerdPlan.cap(context.post().kind().plan().open().size());
        switch (HerdPlan.decide(adults, babies, ready.size(), cap)) {
            case BREED -> {
                Pair pair = new Pair(ready.get(0).getUUID(), ready.get(1).getUUID());
                if (ColonyStock.count(context.stock(), food) >= 2) {
                    context.shift().task(pair);
                    context.shift().step(teen_pro_YT_BREED);
                    breed(context);
                    return;
                }
                if (context.depotDoor() != null && ColonyStock.count(context.depot(), food) >= 2) {
                    context.shift().task(pair);
                    context.shift().step(teen_pro_YT_FETCH);
                    fetch(context);
                    return;
                }
                String feed = name(feed(context.post().kind()));
                rest(context, RichText.of("screen.colonyloom.work.no_feed", feed));
                context.complain(RichText.of("colonyloom.speech.work_no_feed", feed));
                return;
            }
            case CULL -> {
                if (victim != null && canCull(type)) {
                    context.shift().task(victim.getUUID());
                    context.shift().step(teen_pro_YT_CULL);
                    cull(context);
                    return;
                }
            }
            default -> {}
        }
        if (carried > 0 && context.depotDoor() != null) {
            context.shift().step(teen_pro_YT_CARRY);
            carry(context, type);
            return;
        }
        rest(context, RichText.of("screen.colonyloom.work.watching", Integer.toString(adults + babies), Integer.toString(cap)));
    }

    private static List<Animal> herd(WorkContext context, EntityType<?> type) {
        List<Animal> herd = context.level().getEntitiesOfClass(Animal.class, pen(context), animal -> animal.getType() == type && animal.isAlive());
        return herd.size() > teen_pro_YT_HERD ? new ArrayList<>(herd.subList(0, teen_pro_YT_HERD)) : herd;
    }

    static AABB pen(WorkContext context) {
        BuildPlan plan = context.post().kind().plan();
        BlockPos a = context.world(plan.minX(), -1, 1), b = context.world(plan.maxX(), 3, plan.maxZ());
        return new AABB(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()) + 1, b.getY() + 1, Math.max(a.getZ(), b.getZ()) + 1);
    }

    private static List<BlockPos> ring(WorkContext context) {
        List<BlockPos> cached = context.shift().ring(context.tick());
        if (cached != null) return cached;
        BuildPlan plan = context.post().kind().plan();
        int x0 = plan.minX() - 1, x1 = plan.maxX() + 1, z0 = 0, z1 = plan.maxZ() + 1;
        List<BlockPos> ring = new ArrayList<>();
        for (int x = x0; x <= x1; x++) {
            add(context, ring, x, z0);
            add(context, ring, x, z1);
        }
        for (int z = z0 + 1; z < z1; z++) {
            add(context, ring, x0, z);
            add(context, ring, x1, z);
        }
        context.shift().ring(ring, context.tick());
        return context.shift().ring(context.tick());
    }

    private static void add(WorkContext context, List<BlockPos> ring, int x, int z) {
        BlockPos pos = context.world(x, 0, z);
        for (int dy : new int[]{0, -1, 1}) {
            BlockPos feet = pos.above(dy);
            if (!ColonyJobs.walkable(context.level(), feet)) continue;
            ring.add(feet.immutable());
            return;
        }
    }

    private static BlockPos near(WorkContext context, Vec3 target) {
        BlockPos best = null;
        double nearest = Double.MAX_VALUE;
        for (BlockPos cell : ring(context)) {
            if (context.shift().avoided(cell)) continue;
            double distance = cell.distToCenterSqr(target.x, target.y, target.z);
            if (distance < nearest) {
                nearest = distance;
                best = cell;
            }
        }
        return best == null ? context.door() : best;
    }

    private static Animal animal(WorkContext context, Object task) {
        if (!(task instanceof UUID id)) return null;
        Entity entity = context.level().getEntity(id);
        return entity instanceof Animal animal && animal.isAlive() && pen(context).inflate(2.0D).contains(animal.position()) ? animal : null;
    }

    private static Reach approach(WorkContext context, Vec3 target, String spec) {
        BlockPos spot = near(context, target);
        context.busy(spec);
        Reach reach = context.reach(spot, teen_pro_YT_REACH);
        if (reach == Reach.FAR) context.shift().avoid(spot);
        return reach;
    }

    private void pick(WorkContext context) {
        if (!(context.shift().task() instanceof BlockPos target)) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        Reach reach = approach(context, Vec3.atCenterOf(target), RichText.key("screen.colonyloom.work.collecting"));
        if (reach == Reach.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        context.shift().task(null);
        if (reach == Reach.FAR) return;
        List<Store> bag = context.bag();
        int taken = 0;
        for (ItemEntity item : context.level().getEntitiesOfClass(ItemEntity.class, pen(context).inflate(1.0D),
                entity -> entity.isAlive() && !entity.getItem().isEmpty() && entity.distanceTo(context.body()) <= teen_pro_YT_ARM)) {
            if (taken >= teen_pro_YT_PICKUP) break;
            ItemStack rest = ColonyStock.put(bag, item.getItem());
            if (rest.getCount() == item.getItem().getCount()) continue;
            taken++;
            if (rest.isEmpty()) item.discard();
            else item.setItem(rest);
        }
        if (taken == 0) context.shift().avoid(target);
        else context.learn(Skill.FARMING);
        context.pause(10);
    }

    private void shear(WorkContext context) {
        Animal animal = animal(context, context.shift().task());
        if (!(animal instanceof Sheep sheep) || !sheep.readyForShearing()) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        Reach reach = approach(context, sheep.position(), RichText.key("screen.colonyloom.work.shearing"));
        if (reach == Reach.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        ItemStack shears = tool(context, Items.SHEARS);
        if (reach == Reach.FAR || shears.isEmpty() || context.body().distanceTo(sheep) > teen_pro_YT_ARM) return;
        sheep.setSheared(true);
        context.collect(new ItemStack(wool(sheep.getColor()), 1 + context.random().nextInt(3) + (context.extraYield()?1:0)));
        context.produced();
        context.level().playSound(null, sheep.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.NEUTRAL, 1.0F, 1.0F);
        wear(shears);
        context.swing(sheep.blockPosition());
        context.learn(Skill.FARMING);
        context.pause(20);
    }

    static Item wool(DyeColor color) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(color.getName() + "_wool"));
        return item == Items.AIR ? Items.WHITE_WOOL : item;
    }

    private void milk(WorkContext context) {
        Animal cow = animal(context, context.shift().task());
        if (cow == null || cow.isBaby()) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        Reach reach = approach(context, cow.position(), RichText.key("screen.colonyloom.work.milking"));
        if (reach == Reach.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        if (reach == Reach.FAR || context.body().distanceTo(cow) > teen_pro_YT_ARM) return;
        if (ColonyStock.takeOne(context.own(), stack -> stack.is(Items.BUCKET)).isEmpty()) return;
        context.collect(new ItemStack(Items.MILK_BUCKET));
        context.produced();
        context.level().playSound(null, cow.blockPosition(), SoundEvents.COW_MILK, SoundSource.NEUTRAL, 1.0F, 1.0F);
        context.shift().tend(cow.getUUID(), context.tick());
        context.swing(cow.blockPosition());
        context.learn(Skill.FARMING);
        context.pause(20);
    }

    private void breed(WorkContext context) {
        if (!(context.shift().task() instanceof Pair pair)) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        Animal first = animal(context, pair.first()), second = animal(context, pair.second());
        if (first == null || second == null || !ready(first) || !ready(second)) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        Reach reach = approach(context, first.position(), RichText.key("screen.colonyloom.work.feeding"));
        if (reach == Reach.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        if (reach == Reach.FAR || context.body().distanceTo(first) > teen_pro_YT_ARM) return;
        if (!ColonyStock.take(context.stock(), List.of(new Need(diet(first), context.extraYield()?1:2, "")))) return;
        context.produced();
        first.setInLove(null);
        second.setInLove(null);
        context.swing(first.blockPosition());
        context.learn(Skill.FARMING);
        context.pause(20);
    }

    private static boolean ready(Animal animal) { return (!(animal instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse) || horse.isTamed() && !horse.isVehicle() && horse.getHealth()>=horse.getMaxHealth()) && !animal.isBaby() && animal.getAge() == 0 && animal.canFallInLove() && !animal.isInLove(); }

    private void fetch(WorkContext context) {
        if (!(context.shift().task() instanceof Pair pair)) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        Animal first = animal(context, pair.first());
        if (first == null) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        Reach reach = visit(context, RichText.of("screen.colonyloom.work.fetching", name(feed(context.post().kind()))));
        if (reach == Reach.MOVING) return;
        if (reach == Reach.FAR) {
            context.shift().step(teen_pro_YT_PLAN);
            rest(context, RichText.key("screen.colonyloom.work.no_path"));
            return;
        }
        int moved = ColonyStock.move(context.depot(), context.bag(), diet(first), teen_pro_YT_FOOD);
        context.shift().step(moved > 0 ? teen_pro_YT_BREED : teen_pro_YT_PLAN);
        context.pause(10);
    }

    private void cull(WorkContext context) {
        Animal victim = animal(context, context.shift().task());
        if (victim == null || !canCull(victim.getType()) || victim.isBaby() || victim.hasCustomName() || victim.isLeashed() || victim.isVehicle() || victim.isInLove()) {
            context.shift().step(teen_pro_YT_PLAN);
            return;
        }
        Reach reach = approach(context, victim.position(), RichText.key("screen.colonyloom.work.culling"));
        if (reach == Reach.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        if (reach == Reach.FAR || context.body().distanceTo(victim) > teen_pro_YT_ARM) return;
        context.swing(victim.blockPosition());
        victim.hurt(context.level().damageSources().mobAttack(context.body()), Float.MAX_VALUE);
        context.learn(Skill.FARMING);
        context.pause(20);
    }

    private void carry(WorkContext context, EntityType<?> type) {
        List<Animal> herd = herd(context, type);
        Predicate<ItemStack> food = herd.isEmpty() ? stack -> false : diet(herd.getFirst());
        Drop drop = deliver(context, stack -> !stack.isEmpty() && !food.test(stack));
        if (drop == Drop.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        if (drop == Drop.FULL) full(context);
        else context.pause(10);
    }

    @Override void describe(ColonyBlockKind kind, List<Line> lines) {
        EntityType<?> type = type(kind);
        if (type == null) return;
        lines.add(new Line(RichText.of("screen.colonyloom.work.hint.herd", RichText.key(type.getDescriptionId()), name(feed(kind)),
                Integer.toString(HerdPlan.cap(kind.plan().open().size()))), "", -1));
        if (type == EntityType.HORSE) lines.add(new Line("Разведение","Нужны две здоровые приручённые лошади и золотая морковь. Забоя нет.",-1));
        if (type == EntityType.SHEEP) lines.add(new Line(RichText.key("screen.colonyloom.work.hint.shears"), "", -1));
        if (type == EntityType.COW) lines.add(new Line(RichText.key("screen.colonyloom.work.hint.buckets"), "", -1));
    }
}
