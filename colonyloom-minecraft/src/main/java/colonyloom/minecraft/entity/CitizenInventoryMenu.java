package colonyloom.minecraft.entity;

import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ArmorItem;

/** Vanilla chest protocol. First four rows are the bag. Last row maps to real armor. */
final class CitizenInventoryMenu extends ChestMenu {
    private static final EquipmentSlot[] GEAR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    static boolean accepts(int index,ItemStack stack) {
        return index>=0 && index<GEAR.length && stack.getItem() instanceof ArmorItem armor && armor.getEquipmentSlot()==GEAR[index];
    }
    private static final class Rack extends SimpleContainer {
        final CitizenEntity body;
        Rack(CitizenEntity body) { super(9);this.body=body; }
        @Override public ItemStack getItem(int i) {return i>=0 && i<GEAR.length?body.getItemBySlot(GEAR[i]):ItemStack.EMPTY;}
        @Override public boolean canPlaceItem(int i,ItemStack stack) {return accepts(i,stack);}
        @Override public void setItem(int i,ItemStack stack) {
            if (i<0 || i>=GEAR.length || !stack.isEmpty() && (!accepts(i,stack) || stack.getCount()!=1)) return;
            body.setItemSlot(GEAR[i],stack);
            body.setDropChance(GEAR[i],2f);
            setChanged();
        }
        @Override public ItemStack removeItem(int i,int amount) {
            if (amount<=0) return ItemStack.EMPTY;
            return removeItemNoUpdate(i);
        }
        @Override public ItemStack removeItemNoUpdate(int i) {
            var worn=getItem(i);
            if (!worn.isEmpty()) setItem(i,ItemStack.EMPTY);
            return worn;
        }
    }
    private final CitizenEntity citizen;
    private final UUID citizenId;
    private final long bindingEpoch;
    private final Player viewer;
    private final Predicate<ServerPlayer> authorization;

    CitizenInventoryMenu(int containerId, Inventory playerInventory, CitizenEntity citizen,
            Predicate<ServerPlayer> authorization) {
        super(MenuType.GENERIC_9x5,containerId,playerInventory,new CompoundContainer(citizen.inventory(),new Rack(citizen)),5);
        for (int i=0;i<9;i++) {
            int armor=i,position=CitizenEntity.INVENTORY_SIZE+i;
            var old=slots.get(position);
            var slot=new Slot(old.container,position,old.x,old.y) {
                @Override public boolean mayPlace(ItemStack stack) {return accepts(armor,stack);}
                @Override public int getMaxStackSize(){return 1;}
                @Override public boolean mayPickup(Player player){return armor<GEAR.length && stillValid(player);}
            };
            slot.index=position;
            slots.set(position,slot);
        }
        this.citizen = citizen;
        citizenId = citizen.citizenId();
        bindingEpoch = citizen.bindingEpoch();
        viewer = playerInventory.player;
        this.authorization = authorization;
    }

    @Override
    public boolean stillValid(Player player) {
        return player == viewer && player instanceof ServerPlayer serverPlayer
                && citizen.canOpenInventory(serverPlayer)
                && citizenId.equals(citizen.citizenId())
                && bindingEpoch == citizen.bindingEpoch()
                && authorization.test(serverPlayer);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (stillValid(player)) {
            super.clicked(slotId, button, clickType, player);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotId) {
        if (!stillValid(player) || slotId<0 || slotId>=slots.size()) return ItemStack.EMPTY;
        var source=slots.get(slotId);
        if (slotId>=45 && source.hasItem() && source.mayPickup(player)) {
            for (int i=0;i<4;i++) {
                var target=slots.get(36+i);
                if (!target.hasItem() && target.mayPlace(source.getItem())) {
                    var item=source.remove(1);
                    target.setByPlayer(item);
                    source.onTake(player,item);
                    return item.copy();
                }
            }
        }
        return super.quickMoveStack(player,slotId);
    }
}
