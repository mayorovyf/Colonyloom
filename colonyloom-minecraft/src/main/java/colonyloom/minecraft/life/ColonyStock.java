package colonyloom.minecraft.life;

import colonyloom.core.life.RichText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class ColonyStock {
    record Store(Container container, int from, int to) {
        static Store of(Container container) { return new Store(container, 0, container.getContainerSize()); }

        static Store of(Container container, int from, int to) {
            return new Store(container, Math.max(0, from), Math.min(container.getContainerSize(), to));
        }
    }

    record Need(Predicate<ItemStack> filter, int count, String name) {
        static Need of(Item item, int count) { return new Need(stack -> stack.is(item), count, ColonyStock.name(item)); }

        static Need of(TagKey<Item> tag, Item sample, int count) { return new Need(stack -> stack.is(tag), count, ColonyStock.name(sample)); }
    }

    private record Slot(Container container, int index) {}

    private ColonyStock() {}

    static String name(Item item) {
        String key = item.getDescriptionId();
        return key != null && key.matches("[a-z0-9_.]{1,128}") ? RichText.key(key) : RichText.literal(String.valueOf(key));
    }

    static int count(List<Store> stores, Predicate<ItemStack> filter) {
        int total = 0;
        for (Store store : stores) {
            for (int slot = store.from(); slot < store.to(); slot++) {
                ItemStack stack = store.container().getItem(slot);
                if (!stack.isEmpty() && filter.test(stack)) total += stack.getCount();
            }
        }
        return total;
    }

    static boolean empty(List<Store> stores) {
        for (Store store : stores)
            for (int slot = store.from(); slot < store.to(); slot++) if (!store.container().getItem(slot).isEmpty()) return false;
        return true;
    }

    static ItemStack find(List<Store> stores, Predicate<ItemStack> filter) {
        for (Store store : stores) {
            for (int slot = store.from(); slot < store.to(); slot++) {
                ItemStack stack = store.container().getItem(slot);
                if (!stack.isEmpty() && filter.test(stack)) return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    static ItemStack debit(Container from,int slot,ItemStack expected,int amount) {
        if (amount<=0 || slot<0 || slot>=from.getContainerSize() || expected.isEmpty()) return ItemStack.EMPTY;
        var live=from.getItem(slot);
        if (live.getCount()<amount || !ItemStack.isSameItemSameComponents(live,expected)) return ItemStack.EMPTY;
        var before=live.copy();
        var taken=from.removeItem(slot,amount);
        var left=from.getItem(slot);
        if (taken.getCount()!=amount || !ItemStack.isSameItemSameComponents(taken,before)
                || left.getCount()!=before.getCount()-amount
                || !left.isEmpty() && !ItemStack.isSameItemSameComponents(left,before)) {
            if (!ItemStack.matches(before,left)) from.setItem(slot,before);
            return ItemStack.EMPTY;
        }
        from.setChanged();
        return taken;
    }

    static void refund(Container from,int slot,ItemStack stack) {
        var rest=put(List.of(Store.of(from,slot,slot+1)),stack);
        if (!rest.isEmpty() && !put(List.of(Store.of(from)),rest).isEmpty())
            throw new IllegalStateException("Inventory changed during transfer");
    }

    static int transferSlot(Container from,int slot,ItemStack expected,List<Store> dest,int limit) {
        if (slot<0 || slot>=from.getContainerSize() || limit<=0 || expected.isEmpty()) return 0;
        for (var target:dest)
            if (from==target.container() && slot>=target.from() && slot<target.to()) return 0;
        int count=Math.min(limit,from.getItem(slot).getCount());
        if (count==0) return 0;
        int available=Math.min(count,room(dest,expected.copyWithCount(count)));
        var taken=debit(from,slot,expected,available);
        if (taken.isEmpty()) return 0;
        var rest=put(dest,taken);
        if (!rest.isEmpty()) refund(from,slot,rest);
        return taken.getCount()-rest.getCount();
    }

    static ItemStack takeOne(List<Store> stores, Predicate<ItemStack> filter) {
        for (Store store : stores) {
            for (int slot = store.from(); slot < store.to(); slot++) {
                ItemStack stack = store.container().getItem(slot);
                if (stack.isEmpty() || !filter.test(stack)) continue;
                ItemStack taken=debit(store.container(),slot,stack,1);
                if (!taken.isEmpty()) return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    static Need missing(List<Store> stores, List<Need> needs) {
        Map<Slot, Integer> reserved = new HashMap<>();
        for (Need need : needs) if (!reserve(stores, need, reserved)) return need;
        return null;
    }

    static boolean take(List<Store> stores, List<Need> needs) {
        Map<Slot, Integer> reserved = new HashMap<>();
        for (Need need : needs) if (!reserve(stores, need, reserved)) return false;
        Map<Slot,ItemStack> paid=new HashMap<>();
        for (var entry:reserved.entrySet()) {
            var slot=entry.getKey();
            var taken=debit(slot.container(),slot.index(),slot.container().getItem(slot.index()),entry.getValue());
            if (taken.isEmpty()) {
                paid.forEach((source,stack)->refund(source.container(),source.index(),stack));
                return false;
            }
            paid.put(slot,taken);
        }
        return true;
    }

    private static boolean reserve(List<Store> stores, Need need, Map<Slot, Integer> reserved) {
        int left = need.count();
        for (Store store : stores) {
            for (int index = store.from(); index < store.to() && left > 0; index++) {
                ItemStack stack = store.container().getItem(index);
                if (stack.isEmpty() || !need.filter().test(stack)) continue;
                Slot slot = new Slot(store.container(), index);
                int free = stack.getCount() - reserved.getOrDefault(slot, 0);
                if (free <= 0) continue;
                int share = Math.min(free, left);
                reserved.merge(slot, share, Integer::sum);
                left -= share;
            }
            if (left <= 0) return true;
        }
        return left <= 0;
    }

    static int room(List<Store> stores, ItemStack stack) {
        int room = 0;
        for (Store store : stores) {
            int limit = Math.min(store.container().getMaxStackSize(), stack.getMaxStackSize());
            for (int slot = store.from(); slot < store.to(); slot++) {
                ItemStack present = store.container().getItem(slot);
                if (present.isEmpty()) room += store.container().canPlaceItem(slot, stack) ? limit : 0;
                else if (ItemStack.isSameItemSameComponents(present, stack)) room += Math.max(0, limit - present.getCount());
                if (room >= stack.getCount()) return room;
            }
        }
        return room;
    }

    static ItemStack put(List<Store> stores, ItemStack stack) {
        ItemStack rest = stack.copy();
        for (Store store : stores) {
            if (rest.isEmpty()) break;
            int limit = Math.min(store.container().getMaxStackSize(), rest.getMaxStackSize());
            for (int slot = store.from(); slot < store.to() && !rest.isEmpty(); slot++) {
                ItemStack present = store.container().getItem(slot);
                if (present.isEmpty() || present.getCount() >= limit || !ItemStack.isSameItemSameComponents(present, rest)) continue;
                int moved = Math.min(limit - present.getCount(), rest.getCount());
                present.grow(moved);
                rest.shrink(moved);
                store.container().setChanged();
            }
        }
        for (Store store : stores) {
            if (rest.isEmpty()) break;
            int limit = Math.min(store.container().getMaxStackSize(), rest.getMaxStackSize());
            for (int slot = store.from(); slot < store.to() && !rest.isEmpty(); slot++) {
                if (!store.container().getItem(slot).isEmpty() || !store.container().canPlaceItem(slot, rest)) continue;
                store.container().setItem(slot, rest.split(Math.min(limit, rest.getCount())));
                store.container().setChanged();
            }
        }
        return rest;
    }

    static int move(List<Store> from, List<Store> to, Predicate<ItemStack> filter, int limit) {
        int moved = 0;
        List<ItemStack> blocked = new ArrayList<>();
        for (Store store : from) {
            for (int slot = store.from(); slot < store.to() && moved < limit; slot++) {
                ItemStack stack = store.container().getItem(slot);
                if (stack.isEmpty() || !filter.test(stack) || blocked(blocked, stack)) continue;
                int wanted = Math.min(stack.getCount(), limit - moved);
                var sample=stack.copyWithCount(1);
                int done=transferSlot(store.container(),slot,sample,to,wanted);
                moved+=done;
                if (done<wanted && room(to,sample)==0) blocked.add(sample);
            }
        }
        return moved;
    }

    private static boolean blocked(List<ItemStack> blocked, ItemStack stack) {
        for (ItemStack other : blocked) if (ItemStack.isSameItemSameComponents(other, stack)) return true;
        return false;
    }
}
