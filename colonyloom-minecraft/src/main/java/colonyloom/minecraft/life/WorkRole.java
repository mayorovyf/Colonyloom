package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.content.Skill;
import colonyloom.core.life.structure.BuildCell;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.core.life.work.CraftBook;
import colonyloom.minecraft.life.ColonyJobs.Reach;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

abstract class WorkRole {
    enum Drop { MOVING, DONE, FULL }

    static final double teen_pro_YT_DOOR_REACH = 2.5D;
    static final int teen_pro_YT_SPIRAL = 24;
    static final List<int[]> teen_pro_YT_OFFSETS = spiral(teen_pro_YT_SPIRAL);
    static final WorkRole teen_pro_YT_POST = new WorkPost();
    static final WorkRole EXTRACTION=new WorkMine();
    static final WorkRole FIELD=new WorkField();
    static final WorkRole CLASSROOM=new WorkClassroom();
    static final WorkRole teen_pro_YT_FARM = new WorkFarm();
    static final WorkRole teen_pro_YT_WOOD = new WorkWood();
    static final WorkRole teen_pro_YT_FISH = new WorkFish();
    static final WorkRole teen_pro_YT_HERD = new WorkHerd();
    static final WorkRole teen_pro_YT_CRAFT = new WorkCraft();

    static WorkRole of(ColonyBlockKind kind) {
        if (CraftBook.workshop(kind.id()) != null) return teen_pro_YT_CRAFT;
        return switch (kind) {
            case TOWN_HALL, BUILDER_HUT, RESIDENCE, TAVERN, WAREHOUSE, MYSTICAL_SITE -> null;
            case FARMER, PLANTATION -> teen_pro_YT_FARM;
            case MINER, QUARRY, NETHER_WORKER -> EXTRACTION;
            case BEEKEEPER, FLORIST -> FIELD;
            case SCHOOL, LIBRARY, UNIVERSITY, INSTITUTE, COMBAT_ACADEMY, ARCHERY -> CLASSROOM;
            case LUMBERJACK -> teen_pro_YT_WOOD;
            case FISHERMAN -> teen_pro_YT_FISH;
            case STABLE, SHEPHERD, COWBOY, SWINEHERD, CHICKEN_HERDER, RABBIT_HUTCH -> teen_pro_YT_HERD;
            default -> teen_pro_YT_POST;
        };
    }

    static boolean productive(ColonyBlockKind kind) {
        WorkRole role = of(kind);
        return role != null && role != teen_pro_YT_POST;
    }

    abstract String activity();

    abstract void act(WorkContext context);

    abstract void describe(ColonyBlockKind kind, List<Line> lines);

    static BlockPos station(WorkContext context) {
        BlockPos known = context.shift().station();
        if (known != null) return known;
        BuildCell best = null;
        for (BuildCell cell : context.post().kind().plan().cells()) {
            int rank = rank(cell.material());
            if (rank > 0 && cell.y() == 0 && (best == null || rank > rank(best.material()))) best = cell;
        }
        BlockPos station = best == null ? context.door() : context.world(best.x(), best.y(), best.z()).immutable();
        context.shift().station(station);
        return station;
    }

    private static int rank(BuildMaterial material) {
        return switch (material) {
            case FURNACE -> 4;
            case CRAFTING_TABLE -> 3;
            case BOOKSHELF -> 2;
            case CHEST, HAY -> 1;
            default -> 0;
        };
    }

    static void rest(WorkContext context, String spec) {
        context.reach(station(context), teen_pro_YT_DOOR_REACH);
        context.idle(spec);
    }

    static void full(WorkContext context) {
        rest(context, RichText.key("screen.colonyloom.work.full"));
        context.complain(RichText.key("colonyloom.speech.work_full"));
    }

    static boolean roomy(List<Store> stores) {
        for (Store store : stores)
            for (int slot = store.from(); slot < store.to(); slot++) if (store.container().getItem(slot).isEmpty()) return true;
        return false;
    }

    static Drop deliver(WorkContext context, Predicate<ItemStack> cargo, Predicate<ItemStack> spare, int keep) {
        List<Store> bag = context.bag();
        Predicate<ItemStack> plain = stack -> cargo.test(stack) && !spare.test(stack);
        int extra = Math.max(0, ColonyStock.count(bag, stack -> cargo.test(stack) && spare.test(stack)) - keep);
        int load = ColonyStock.count(bag, plain) + extra;
        if (load <= 0) return Drop.DONE;
        BlockPos depot = context.depotDoor();
        boolean home = depot == null || context.shift().avoided(depot);
        BlockPos target = home ? context.door() : depot;
        context.busy(RichText.key(home ? "screen.colonyloom.work.storing" : "screen.colonyloom.work.delivering"));
        Reach reach = context.reach(target, teen_pro_YT_DOOR_REACH);
        if (reach == Reach.MOVING) return Drop.MOVING;
        if (reach==Reach.FAR && home) return Drop.FULL;
        if (reach == Reach.FAR && !home) {
            context.shift().avoid(depot);
            return Drop.MOVING;
        }
        List<Store> to = home ? context.own() : context.depot();
        int moved = ColonyStock.move(bag, to, plain, Integer.MAX_VALUE);
        if (extra > 0) moved += ColonyStock.move(bag, to, stack -> cargo.test(stack) && spare.test(stack), extra);
        if (moved>0 && !home) context.service().minds().success(context.worker(),colonyloom.core.life.state.SkillTree.LOGISTICS,Skill.HAULING);
        if (moved > 0 && !home) context.learn(Skill.HAULING, Math.max(1, moved / 16));
        return moved < load ? Drop.FULL : Drop.DONE;
    }

    static Drop deliver(WorkContext context, Predicate<ItemStack> cargo) { return deliver(context, cargo, stack -> false, 0); }

    static Reach visit(WorkContext context, String spec) {
        BlockPos depot = context.depotDoor();
        if (depot == null) return Reach.FAR;
        context.busy(spec);
        Reach reach = context.reach(depot, teen_pro_YT_DOOR_REACH);
        if (reach == Reach.FAR) context.shift().avoid(depot);
        return reach;
    }

    static ItemStack tool(WorkContext context, Predicate<ItemStack> kind) {
        boolean nearby=context.door().distToCenterSqr(context.body().position())<=16
                && ResidentRoute.clear(context.body(),context.door(),context.body().getEyePosition());
        return WorkerGear.tool(context.body(),nearby?context.stock():List.of(),kind,context.building().tier());
    }

    static ItemStack tool(WorkContext context, TagKey<Item> tag) { return tool(context, stack -> stack.is(tag)); }

    static ItemStack tool(WorkContext context, Item item) { return tool(context, stack -> stack.is(item)); }

    static void wear(ItemStack tool) {
        if (tool.isEmpty() || !tool.isDamageableItem()) return;
        int damage = tool.getDamageValue() + 1;
        if (damage >= tool.getMaxDamage()) tool.shrink(1);
        else tool.setDamageValue(damage);
    }

    static String name(Item item) { return ColonyStock.name(item); }

    private static List<int[]> spiral(int radius) {
        List<int[]> offsets = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) if (x * x + z * z <= radius * radius) offsets.add(new int[]{x, z});
        offsets.sort(Comparator.comparingInt((int[] offset) -> offset[0] * offset[0] + offset[1] * offset[1]).thenComparingInt(offset -> offset[0]).thenComparingInt(offset -> offset[1]));
        return List.copyOf(offsets);
    }

    static final class WorkPost extends WorkRole {
        @Override String activity() { return LifeIds.teen_pro_YT_WORK_POST; }

        static boolean patrol(ColonyBlockKind kind,colonyloom.minecraft.entity.CitizenEntity actor,int tier) {
            if (kind!=ColonyBlockKind.GUARD_TOWER && kind!=ColonyBlockKind.BARRACKS
                    && kind!=ColonyBlockKind.BARRACKS_TOWER && kind!=ColonyBlockKind.GATEHOUSE) return false;
            if (actor.getHealth()<actor.getMaxHealth()*.6f) return false;
            var hand=actor.getMainHandItem();
            return hand.is(net.minecraft.tags.ItemTags.SWORDS) && WorkerGear.rank(hand)<=tier
                    || !WorkerGear.tool(actor,List.of(),s->s.is(net.minecraft.tags.ItemTags.SWORDS),tier).isEmpty();
        }

        @Override void act(WorkContext context) {
            if (patrol(context.post().kind(),context.body(),context.building().tier())) {
                context.service().routes().patrol(context);
                return;
            }
            var arrival=context.reach(station(context),teen_pro_YT_DOOR_REACH);
            if (arrival==Reach.FAR) {
                context.idle(RichText.key("screen.colonyloom.work.no_path"));
                return;
            }
            boolean walking=arrival==Reach.MOVING;
            context.busy(RichText.key(walking ? "screen.colonyloom.work.going" : "screen.colonyloom.work.at_post"));
            if (!walking && context.post().kind()==ColonyBlockKind.INFIRMARY) treatPoison(context);
            if (!walking && context.post().kind()==ColonyBlockKind.GRAVEYARD) tendFlowers(context);
            if (!walking && context.random().nextInt(4) == 0) context.swing(station(context));
            context.pause(60);
        }

        private void treatPoison(WorkContext c) {
            var poison=net.minecraft.world.effect.MobEffects.POISON;
            for (var patient:c.level().getEntitiesOfClass(colonyloom.minecraft.entity.CitizenEntity.class,c.body().getBoundingBox().inflate(3))) {
                if (!patient.isAlive() || !patient.hasEffect(poison) || !c.body().hasLineOfSight(patient)) continue;
                var state=c.service().life().byBody(patient.citizenId());
                if (state==null || !state.colonyId().equals(c.post().colony())) continue;
                var honey=ColonyStock.takeOne(c.stock(),s->s.is(net.minecraft.world.item.Items.HONEY_BOTTLE));
                if (honey.isEmpty()) return;
                if (!patient.removeEffect(poison)) {c.collect(honey);return;}
                c.collect(new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE));
                c.learn(Skill.MEDICINE);c.swing(patient.blockPosition());
                return;
            }
        }

        private void tendFlowers(WorkContext c) {
            var blocks=net.minecraft.world.level.block.Blocks.POTTED_POPPY.defaultBlockState();
            for (var p:BlockPos.betweenClosed(c.body().blockPosition().offset(-2,-1,-2),c.body().blockPosition().offset(2,1,2))) {
                if (!c.level().isLoaded(p) || !c.level().getBlockState(p).is(net.minecraft.world.level.block.Blocks.FLOWER_POT)
                        || !blocks.canSurvive(c.level(),p) || !ResidentRoute.clear(c.body(),p,c.body().getEyePosition())
                        || !c.service().territory(c.post().colony()).contains(new colonyloom.core.colony.WorldPosition(
                                c.level().dimension().location().toString(),p.getX(),p.getY(),p.getZ()))) continue;
                var flower=ColonyStock.takeOne(c.stock(),s->s.is(net.minecraft.world.item.Items.POPPY));
                if (flower.isEmpty()) return;
                if (!c.level().setBlockAndUpdate(p,blocks)) c.collect(flower);
                else {c.learn(Skill.FARMING);c.swing(p);}
                return;
            }
        }

        @Override void describe(ColonyBlockKind kind, List<Line> lines) {
            String hint = switch (kind) {
                case GATEHOUSE, GUARD_TOWER, BARRACKS, BARRACKS_TOWER -> "frontier.guard";
                case UNIVERSITY -> "frontier.books";
                default -> "screen.colonyloom.work.hint.post";
            };
            lines.add(new Line(RichText.key(hint), "", -1));
        }
    }
}
