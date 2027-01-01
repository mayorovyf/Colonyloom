package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.core.life.content.LifeIds;
import colonyloom.core.life.work.CraftBook;
import colonyloom.core.life.work.CraftBook.Part;
import colonyloom.core.life.work.CraftBook.Recipe;
import colonyloom.core.life.work.CraftBook.Workshop;
import colonyloom.core.life.work.CraftPlan;
import colonyloom.minecraft.life.ColonyJobs.Reach;
import colonyloom.minecraft.life.ColonyStock.Need;
import colonyloom.minecraft.life.ColonyStock.Store;
import colonyloom.minecraft.life.block.ColonyBlockKind;
import colonyloom.minecraft.life.net.LifePayloads.Line;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

final class WorkCraft extends WorkRole {
    static final int teen_pro_YT_PLAN = 0, teen_pro_YT_FETCH = 1, teen_pro_YT_MAKE = 2, teen_pro_YT_LOAD = 3, teen_pro_YT_DROP = 4;
    static final int teen_pro_YT_KEEP = 16;
    static final int teen_pro_YT_CARRY_AT = 16;
    static final int teen_pro_YT_HOLD = 1_200;
    static final int teen_pro_YT_SHOWN = 12;

    record Task(int recipe, int batch, CraftPlan.Fuel fuel, String wood) {}

    @Override String activity() { return LifeIds.teen_pro_YT_WORK_CRAFT; }

    @Override void act(WorkContext context) {
        Workshop shop = CraftBook.workshop(context.post().kind().id());
        if (shop == null) {
            rest(context, RichText.key("screen.colonyloom.work.off"));
            return;
        }
        switch (context.shift().step()) {
            case teen_pro_YT_FETCH -> fetch(context, shop);
            case teen_pro_YT_MAKE -> make(context, shop);
            case teen_pro_YT_LOAD -> load(context, shop);
            case teen_pro_YT_DROP -> drop(context, shop);
            default -> plan(context, shop);
        }
    }

    static int requested(Workshop shop,List<OrderOffice.Need> requests,java.util.function.IntUnaryOperator targets) {
        for (var wanted:requests) {
            for (int i=0;i<shop.recipes().size();i++) {
                if (targets.applyAsInt(i)<=0) continue;
                var item=WorkItems.item(shop.recipes().get(i).main().id());
                if (item!=Items.AIR && wanted.matches(new ItemStack(item))) return i;
            }
        }
        return -1;
    }

    private static int urgent(WorkContext context,Workshop shop) {
        return requested(shop,context.service().sites().shortages(context.post().colony()),
                i->context.building().recipeTarget(i,shop.recipes().get(i).limit()));
    }

    private void plan(WorkContext context, Workshop shop) {
        Set<String> products = shop.products();
        boolean deliver = context.depotDoor() != null && context.tick() >= context.shift().hold();
        if (deliver && ColonyStock.count(context.bag(), WorkItems.any(shop.goods())) > 0) {
            context.shift().step(teen_pro_YT_DROP);
            drop(context, shop);
            return;
        }
        int priority=urgent(context,shop);
        String requested=priority<0?null:shop.recipes().get(priority).main().id();
        Map<String,Integer> local=WorkItems.census(context.own(),products);
        boolean urgentLoad=requested!=null && local.getOrDefault(requested,0)>0;
        if (deliver && roomy(context.bag()) && (urgentLoad || spare(shop,local)>=teen_pro_YT_CARRY_AT)) {
            context.shift().step(teen_pro_YT_LOAD);
            load(context, shop);
            return;
        }
        Set<String> keys = shop.keys();
        Map<String, Integer> mine = WorkItems.census(context.stock(), keys), far = WorkItems.census(context.depot(), keys);
        int preferred=context.building().preferredRecipe();
        var orders=context.jobs().supply();
        var directive=orders.craft(context,shop,mine,priority);
        if (directive!=null && directive.waiting()) {
            var need=shop.recipes().get(directive.index()).inputs().stream()
                    .filter(p->mine.getOrDefault(p.id(),0)<p.count()).map(Part::id).findFirst().orElse(CraftBook.teen_pro_YT_COALS);
            context.idle(RichText.of("screen.colonyloom.work.no_input",WorkItems.name(need)));
            context.pause(30);
            return;
        }
        int cursor=directive!=null?directive.index():preferred>=0?preferred:priority>=0?priority:context.shift().cursor();
        CraftPlan.Choice choice = CraftPlan.choose(shop.recipes(), cursor, new CraftPlan.Stock() {
            @Override public int own(String id) { return mine.getOrDefault(id, 0); }

            @Override public int depot(String id) { return far.getOrDefault(id, 0); }

            @Override public boolean local(String id) { return WorkItems.local(id); }
        },i->{
            var recipe=shop.recipes().get(i);
            int target=context.building().recipeTarget(i,recipe.limit());
            if (directive!=null) {
                if (directive.index()!=i || target<=0) return 0;
                int held=mine.getOrDefault(recipe.main().id(),0)+far.getOrDefault(recipe.main().id(),0);
                return Math.min(target,held+recipe.main().count());
            }
            if (preferred!=i && restricted(context,recipe)) return 0;
            return target;
        });
        if (deliver && choice.kind()!=CraftPlan.Kind.MAKE && choice.kind()!=CraftPlan.Kind.FETCH
                && roomy(context.bag()) && spare(shop,local)>0) {
            context.shift().step(teen_pro_YT_LOAD);
            load(context,shop);
            return;
        }
        switch (choice.kind()) {
            case MAKE, FETCH -> {
                context.shift().task(new Task(choice.recipe(), choice.batch(), choice.fuel(), choice.wood()));
                context.shift().cursor(choice.recipe() + 1);
                context.shift().timer(0);
                context.shift().step(choice.kind() == CraftPlan.Kind.MAKE ? teen_pro_YT_MAKE : teen_pro_YT_FETCH);
                if (choice.kind() == CraftPlan.Kind.MAKE) make(context, shop);
                else fetch(context, shop);
            }
            case MISSING -> {
                int index=preferred>=0?preferred:Math.floorMod(context.shift().cursor(),shop.recipes().size());
                if (preferred>=0 || !restricted(context,shop.recipes().get(index))) orders.missing(context,shop,index,mine);
                if (preferred<0) context.shift().cursor(index+1);
                String what = WorkItems.name(choice.missing());
                rest(context, RichText.of("screen.colonyloom.work.no_input", what));
                context.complain(RichText.of("colonyloom.speech.work_missing", what));
            }
            default -> rest(context, RichText.key("screen.colonyloom.work.stocked"));
        }
    }

    private static boolean restricted(WorkContext c,Recipe r) {
        return c.post().kind()==ColonyBlockKind.BLACKSMITH || c.post().kind()==ColonyBlockKind.CARPENTER_HUT;
    }

    private static int spare(Workshop shop, Map<String, Integer> own) {
        Set<String> materials = shop.materials();
        int total = 0;
        for (Map.Entry<String, Integer> entry : own.entrySet()) total += Math.max(0, entry.getValue() - (materials.contains(entry.getKey()) ? teen_pro_YT_KEEP : 0));
        return total;
    }

    private void fetch(WorkContext context, Workshop shop) {
        Recipe recipe = recipe(context, shop);
        if (recipe == null) return;
        Task task = (Task) context.shift().task();
        Reach reach = visit(context, RichText.of("screen.colonyloom.work.fetching", WorkItems.name(recipe.inputs().getFirst().id())));
        if (reach == Reach.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        if (reach == Reach.FAR) {
            rest(context, RichText.key("screen.colonyloom.work.no_path"));
            return;
        }
        List<Store> depot = context.depot(), bag = context.bag(), stock = context.stock();
        int batches = recipe.fire() ? task.batch() : CraftBook.teen_pro_YT_CRAFT_BATCH, wanted = 0, moved = 0;
        for (Part part : recipe.inputs()) {
            if (recipe.local() || WorkItems.local(part.id())) continue;
            Predicate<ItemStack> filter = WorkItems.filter(part.id());
            int want = part.count() * batches - ColonyStock.count(stock, filter);
            if (want <= 0) continue;
            wanted += want;
            moved += ColonyStock.move(depot, bag, filter, want);
        }
        if (recipe.fire() && task.fuel() == CraftPlan.Fuel.COAL) {
            Predicate<ItemStack> coal = WorkItems.filter(CraftBook.teen_pro_YT_COALS);
            if (ColonyStock.count(stock, coal) < 1) {
                wanted++;
                moved += ColonyStock.move(depot, bag, coal, 1);
            }
        }
        if (wanted > 0 && moved == 0) {
            if (!roomy(bag)) full(context);
            else rest(context, RichText.of("screen.colonyloom.work.no_input", WorkItems.name(recipe.inputs().getFirst().id())));
            return;
        }
        context.pause(10);
    }

    private void make(WorkContext context, Workshop shop) {
        Recipe recipe = recipe(context, shop);
        if (recipe == null) return;
        Task task = (Task) context.shift().task();
        BlockPos station = station(context);
        String what = WorkItems.name(recipe.main().id());
        if (context.shift().timer() == 0) {
            Reach reach = context.reach(station, teen_pro_YT_DOOR_REACH);
            context.busy(RichText.of("screen.colonyloom.work.crafting", what));
            if (reach == Reach.MOVING) return;
            if (reach==Reach.FAR) {
                context.shift().step(teen_pro_YT_PLAN);
                rest(context,RichText.key("screen.colonyloom.work.no_path"));
                return;
            }
            int target=context.building().recipeTarget(task.recipe(),recipe.limit());
            var outputFilter=WorkItems.filter(recipe.main().id());
            if (ColonyStock.count(context.stock(),outputFilter)+ColonyStock.count(context.depot(),outputFilter)>=target) {
                context.shift().step(teen_pro_YT_PLAN);
                context.shift().task(null);
                context.pause(10);
                return;
            }
            List<ItemStack> outputs = roll(context, recipe, task.batch());
            List<Store> stock = context.stock(), shelves = new ArrayList<>(context.own());
            shelves.addAll(context.bag());
            for (ItemStack output : outputs) {
                if (ColonyStock.room(shelves, output) >= output.getCount()) continue;
                boolean waiting = ColonyStock.count(context.bag(), WorkItems.any(shop.goods())) > 0
                        || spare(shop, WorkItems.census(context.own(), shop.products())) > 0;
                context.shift().step(teen_pro_YT_PLAN);
                if (waiting && context.depotDoor() != null && context.tick() >= context.shift().hold()) context.shift().step(teen_pro_YT_LOAD);
                else full(context);
                return;
            }
            List<Need> needs = new ArrayList<>();
            for (Part part : recipe.inputs()) needs.add(new Need(WorkItems.filter(part.id()), part.count() * task.batch(), WorkItems.name(part.id())));
            if (task.fuel() == CraftPlan.Fuel.COAL) needs.add(new Need(WorkItems.filter(CraftBook.teen_pro_YT_COALS), 1, WorkItems.name(CraftBook.teen_pro_YT_COALS)));
            if (task.fuel() == CraftPlan.Fuel.WOOD && task.wood() != null) needs.add(new Need(WorkItems.filter(task.wood()), 1, WorkItems.name(task.wood())));
            if (!ColonyStock.take(stock, needs)) {
                context.shift().step(teen_pro_YT_PLAN);
                context.pause(20);
                return;
            }
            // Only grant a real rolled product after charging the entire recipe.
            // Never reroll when the shelves are full or duplicate a by-product.
            ItemStack extra=ItemStack.EMPTY;
            for (var product:outputs) if (outputFilter.test(product)) {
                if (context.extraYield()) {
                    int total=ColonyStock.count(context.stock(),outputFilter)+ColonyStock.count(context.depot(),outputFilter);
                    for (var out:outputs) if (outputFilter.test(out)) total+=out.getCount();
                    if (total<target) extra=product.copyWithCount(1);
                }
                context.produced();
                break;
            }
            if (!extra.isEmpty()) outputs.add(extra);
            for (ItemStack output : outputs) {
                ItemStack rest = ColonyStock.put(shelves, output);
                if (!rest.isEmpty()) Block.popResource(context.level(), station.above(), rest);
            }
            context.shift().timer(context.tick() + context.pace(shop.skill(), recipe.ticks() * task.batch()));
            context.learn(shop.skill(), task.batch());
            context.swing(station);
            SoundEvent sound = sound(context.post().kind(), recipe);
            if (sound != null) context.level().playSound(null, station, sound, SoundSource.BLOCKS, 0.6F, 0.9F + context.random().nextFloat() * 0.2F);
            context.pause(20);
            return;
        }
        if (context.tick() < context.shift().timer()) {
            context.busy(RichText.of("screen.colonyloom.work.crafting", what));
            context.reach(station, teen_pro_YT_DOOR_REACH);
            if (context.random().nextInt(2) == 0) context.swing(station);
            if (recipe.fire()) context.level().sendParticles(ParticleTypes.SMOKE, station.getX() + 0.5D, station.getY() + 1.1D, station.getZ() + 0.5D, 2, 0.15D, 0.05D, 0.15D, 0.01D);
            context.pause(20);
            return;
        }
        context.shift().timer(0);
        context.shift().task(null);
        context.shift().step(teen_pro_YT_PLAN);
        context.pause(10);
    }

    private void load(WorkContext context, Workshop shop) {
        context.busy(RichText.key("screen.colonyloom.work.delivering"));
        Reach reached=context.reach(context.door(),teen_pro_YT_DOOR_REACH);
        if (reached==Reach.MOVING) return;
        if (reached==Reach.FAR) {
            context.shift().step(teen_pro_YT_PLAN);
            context.shift().hold(context.tick()+200);
            rest(context,RichText.key("screen.colonyloom.work.no_path"));
            return;
        }
        Set<String> materials = shop.materials();
        List<Store> own = context.own(), bag = context.bag();
        int priority=urgent(context,shop);
        String urgent=priority<0?null:shop.recipes().get(priority).main().id();
        for (String product : shop.products()) {
            Predicate<ItemStack> filter = WorkItems.filter(product);
            int amount = ColonyStock.count(own, filter) - (materials.contains(product) && !product.equals(urgent) ? teen_pro_YT_KEEP : 0);
            if (amount > 0) ColonyStock.move(own, bag, filter, amount);
        }
        context.shift().step(teen_pro_YT_DROP);
    }

    private void drop(WorkContext context, Workshop shop) {
        Drop drop = deliver(context, WorkItems.any(shop.products()));
        if (drop == Drop.MOVING) return;
        context.shift().step(teen_pro_YT_PLAN);
        if (drop == Drop.FULL) {
            context.shift().hold(context.tick() + teen_pro_YT_HOLD);
            context.complain(RichText.key("colonyloom.speech.work_depot_full"));
        }
        context.pause(10);
    }

    private static Recipe recipe(WorkContext context, Workshop shop) {
        if (!(context.shift().task() instanceof Task task) || task.recipe() < 0 || task.recipe() >= shop.recipes().size()) {
            context.shift().step(teen_pro_YT_PLAN);
            context.shift().timer(0);
            context.pause(10);
            return null;
        }
        return shop.recipes().get(task.recipe());
    }

    private static List<ItemStack> roll(WorkContext context, Recipe recipe, int batch) {
        List<ItemStack> outputs = new ArrayList<>();
        for (Part part : recipe.outputs()) {
            Item item = WorkItems.item(part.id());
            if (item == Items.AIR) continue;
            int amount = 0;
            for (int i = 0; i < batch; i++) if (part.chance() >= 100 || context.random().nextInt(100) < part.chance()) amount += part.count();
            while (amount > 0) {
                int stack = Math.min(amount, new ItemStack(item).getMaxStackSize());
                outputs.add(new ItemStack(item, stack));
                amount -= stack;
            }
        }
        return outputs;
    }

    private static SoundEvent sound(ColonyBlockKind kind, Recipe recipe) {
        return switch (kind) {
            case COOK, KITCHEN -> SoundEvents.SMOKER_SMOKE;
            case CRUSHER -> SoundEvents.GRINDSTONE_USE;
            case SIFTER -> SoundEvents.SAND_BREAK;
            case STONEMASON -> SoundEvents.VILLAGER_WORK_MASON;
            case FLETCHER -> SoundEvents.VILLAGER_WORK_FLETCHER;
            case COMPOSTER -> SoundEvents.COMPOSTER_FILL_SUCCESS;
            case BLACKSMITH -> SoundEvents.ANVIL_USE;
            case MECHANIC -> SoundEvents.SMITHING_TABLE_USE;
            case CONCRETE_MIXER -> SoundEvents.BUCKET_EMPTY;
            case DYER -> recipe.fire() ? SoundEvents.FURNACE_FIRE_CRACKLE : SoundEvents.DYE_USE;
            default -> recipe.fire() ? SoundEvents.FURNACE_FIRE_CRACKLE : SoundEvents.VILLAGER_WORK_MASON;
        };
    }

    @Override void describe(ColonyBlockKind kind, List<Line> lines) {
        Workshop shop = CraftBook.workshop(kind.id());
        if (shop == null) return;
        lines.add(new Line(RichText.key("screen.colonyloom.work.hint.craft"), "", -1));
        List<Recipe> recipes = shop.recipes();
        for (int i = 0; i < Math.min(teen_pro_YT_SHOWN, recipes.size()); i++) {
            Recipe recipe = recipes.get(i);
            lines.add(new Line(output(recipe.main()), inputs(recipe), -1));
        }
        if (recipes.size() > teen_pro_YT_SHOWN) lines.add(new Line(RichText.of("screen.colonyloom.hut.more", Integer.toString(recipes.size() - teen_pro_YT_SHOWN)), "", -1));
    }

    static String output(Part part) {
        String name = WorkItems.name(part.id());
        if (part.chance() < 100) return RichText.of("screen.colonyloom.work.chance", name, Integer.toString(part.chance()));
        return part.count() > 1 ? RichText.of("screen.colonyloom.work.amount", Integer.toString(part.count()), name) : name;
    }

    static String inputs(Recipe recipe) {
        List<String> parts = new ArrayList<>();
        for (Part part : recipe.inputs()) {
            String name = WorkItems.name(part.id());
            parts.add(part.count() > 1 ? RichText.nested(RichText.of("screen.colonyloom.work.amount", Integer.toString(part.count()), name)) : name);
        }
        String value = switch (parts.size()) {
            case 1 -> parts.getFirst();
            case 2 -> RichText.of("screen.colonyloom.work.parts2", parts.get(0), parts.get(1));
            case 3 -> RichText.of("screen.colonyloom.work.parts3", parts.get(0), parts.get(1), parts.get(2));
            default -> RichText.of("screen.colonyloom.work.parts_more", parts.get(0), parts.get(1), parts.get(2));
        };
        if (!recipe.fire()) return value;
        return RichText.of("screen.colonyloom.work.fired", value.startsWith("@") ? RichText.nested(value) : value);
    }
}
