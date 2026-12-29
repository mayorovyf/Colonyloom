package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import colonyloom.core.life.structure.BuildMaterial;
import colonyloom.minecraft.life.ColonyStock.Store;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class WorkItems {
    private static final Map<String, Item> teen_pro_YT_ITEMS = new ConcurrentHashMap<>();
    private static final Map<String, TagKey<Item>> teen_pro_YT_TAGS = new ConcurrentHashMap<>();

    private WorkItems() {}

    static boolean tag(String id) { return id.startsWith("#"); }

    static Item item(String id) {
        if (tag(id)) return Items.AIR;
        return teen_pro_YT_ITEMS.computeIfAbsent(id, key -> {
            ResourceLocation location = ResourceLocation.tryParse(key);
            return location == null ? Items.AIR : BuiltInRegistries.ITEM.get(location);
        });
    }

    static TagKey<Item> tagKey(String id) {
        if (!tag(id)) return null;
        return teen_pro_YT_TAGS.computeIfAbsent(id, key -> {
            ResourceLocation location = ResourceLocation.tryParse(key.substring(1));
            return TagKey.create(Registries.ITEM, location == null ? ResourceLocation.withDefaultNamespace("air") : location);
        });
    }

    static boolean known(String id) { return tag(id) || item(id) != Items.AIR; }

    static boolean matches(String id, ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (tag(id)) return stack.is(tagKey(id));
        Item item = item(id);
        return item != Items.AIR && stack.is(item);
    }

    static Predicate<ItemStack> filter(String id) { return stack -> matches(id, stack); }

    static Predicate<ItemStack> any(Collection<String> ids) {
        List<String> copy = List.copyOf(ids);
        return stack -> {
            for (String id : copy) if (matches(id, stack)) return true;
            return false;
        };
    }

    static ItemStack sample(String id) {
        if (!tag(id)) {
            Item item = item(id);
            return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
        }
        Optional<HolderSet.Named<Item>> set = BuiltInRegistries.ITEM.getTag(tagKey(id));
        if (set.isEmpty() || set.get().size() == 0) return ItemStack.EMPTY;
        return new ItemStack(set.get().get(0).value());
    }

    static boolean local(String id) {
        ItemStack sample = sample(id);
        if (sample.isEmpty()) return false;
        for (BuildMaterial material : BuildMaterial.values())
            if (material != BuildMaterial.CLEAR && ColonyMaterials.matches(material, sample)) return true;
        return false;
    }

    static String name(String id) {
        if (tag(id)) {
            String path = id.substring(id.indexOf(':') + 1).replaceAll("[^a-z0-9_]", "_");
            return RichText.key("screen.colonyloom.work.tag." + path);
        }
        Item item = item(id);
        return item == Items.AIR ? RichText.literal(id) : ColonyStock.name(item);
    }

    static Map<String, Integer> census(List<Store> stores, Collection<String> ids) {
        Map<Item, String> items = new IdentityHashMap<>();
        List<String> tags = new ArrayList<>();
        for (String id : ids) {
            if (tag(id)) tags.add(id);
            else if (item(id) != Items.AIR) items.put(item(id), id);
        }
        Map<String, Integer> counts = new HashMap<>();
        for (Store store : stores) {
            for (int slot = store.from(); slot < store.to(); slot++) {
                ItemStack stack = store.container().getItem(slot);
                if (stack.isEmpty()) continue;
                String id = items.get(stack.getItem());
                if (id != null) counts.merge(id, stack.getCount(), Integer::sum);
                for (String tag : tags) if (stack.is(tagKey(tag))) counts.merge(tag, stack.getCount(), Integer::sum);
            }
        }
        return counts;
    }
}
