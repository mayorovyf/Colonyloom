package colonyloom.minecraft.life;

import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.ColonyStock.Store;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;

final class WorkerGear {
    private WorkerGear() {}

    static int rank(ItemStack stack) {
        if (stack.getItem() instanceof TieredItem item) {
            var tier=item.getTier();
            if (tier==Tiers.NETHERITE) return 5;
            if (tier==Tiers.DIAMOND) return 4;
            if (tier==Tiers.IRON) return 3;
            if (tier==Tiers.STONE || tier==Tiers.GOLD) return 2;
            if (tier==Tiers.WOOD) return 1;
            return 5;
        }
        if (stack.getItem() instanceof ArmorItem armor) {
            var type=armor.getMaterial();
            if (type.equals(ArmorMaterials.NETHERITE)) return 5;
            if (type.equals(ArmorMaterials.DIAMOND)) return 4;
            if (type.equals(ArmorMaterials.IRON)) return 3;
            if (type.equals(ArmorMaterials.CHAIN) || type.equals(ArmorMaterials.GOLD)) return 2;
            if (type.equals(ArmorMaterials.LEATHER)) return 1;
            return 5;
        }
        return 1;
    }

    private record Pick(Container from,int slot,ItemStack stack) {}
    private static Pick best(List<Store> stores,Predicate<ItemStack> filter,int tier,int min) {
        Pick pick=null;
        for (var s:stores) for (int i=s.from();i<s.to();i++) {
            var stack=s.container().getItem(i);
            if (stack.isEmpty() || !filter.test(stack)) continue;
            int rank=rank(stack);
            if (rank>tier || rank<=min || stack.isDamageableItem() && stack.getDamageValue()>=stack.getMaxDamage()) continue;
            min=rank;
            pick=new Pick(s.container(),i,stack);
            if (rank==tier) return pick;
        }
        return pick;
    }

    static ItemStack tool(CitizenEntity body,List<Store> sources,Predicate<ItemStack> filter,int tier) {
        var inv=body.inventory();
        var all=new ArrayList<Store>();
        all.add(Store.of(inv));
        all.addAll(sources);
        var chosen=best(all,filter,tier,0);
        if (chosen==null) return ItemStack.EMPTY;
        if (chosen.from()==inv) return chosen.stack();
        for (int i=0;i<inv.getContainerSize();i++) if (inv.getItem(i).isEmpty()) {
            var real=chosen.from().removeItem(chosen.slot(),1);
            chosen.from().setChanged();
            inv.setItem(i,real);
            return inv.getItem(i);
        }
        var held=best(List.of(Store.of(inv)),filter,tier,0);
        return held==null?ItemStack.EMPTY:held.stack();
    }

    static void armor(CitizenEntity body,List<Store> stock,int tier) {
        List<Store> all=new ArrayList<>();
        all.add(Store.of(body.inventory()));
        all.addAll(stock);
        for (var slot:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)) {
            var worn=body.getItemBySlot(slot);
            if (!worn.isEmpty() && !(worn.getItem() instanceof ArmorItem)) continue;
            var pick=best(all,s -> s.getItem() instanceof ArmorItem a && a.getEquipmentSlot()==slot,
                    tier,worn.isEmpty()?0:rank(worn));
            if (pick==null || pick.stack().getCount()!=1) continue;
            if (!worn.isEmpty() && !pick.from().canPlaceItem(pick.slot(),worn)) continue;
            var next=pick.from().removeItem(pick.slot(),1);
            if (next.isEmpty()) continue;
            body.setItemSlot(slot,next);
            body.setDropChance(slot,2F);
            if (!worn.isEmpty()) pick.from().setItem(pick.slot(),worn);
            pick.from().setChanged();
        }
    }
}
