package colonyloom.minecraft.entity;

import com.mojang.datafixers.util.Pair;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class CitizenInventoryMenu extends AbstractContainerMenu {
    public static final int BAG=CitizenEntity.INVENTORY_SIZE;
    public static final int HAND=BAG+4;
    public static final int PLAYER=HAND+1;
    public static final int BAG_X=127;
    private static final EquipmentSlot[] GEAR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,
            EquipmentSlot.FEET,EquipmentSlot.OFFHAND};
    private static final ResourceLocation[] ICONS={InventoryMenu.EMPTY_ARMOR_SLOT_HELMET,
            InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE,InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS,
            InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS,InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD};

    @FunctionalInterface
    public interface Opener {
        boolean open(ServerPlayer viewer,CitizenEntity citizen,Predicate<ServerPlayer> permission);
    }
    private static volatile Opener opener;
    public static void registerOpener(Opener loader) {opener=Objects.requireNonNull(loader);}
    static boolean open(ServerPlayer viewer,CitizenEntity citizen,Predicate<ServerPlayer> permission) {
        return opener!=null && opener.open(viewer,citizen,permission);
    }

    private final CitizenEntity citizen;
    private final UUID citizenId;
    private final long bindingEpoch;
    private final Player viewer;
    private final Predicate<ServerPlayer> authorization;
    private final int entityId;

    public static CitizenInventoryMenu client(MenuType<CitizenInventoryMenu> type,int id,Inventory inv,int entityId) {
        return new CitizenInventoryMenu(type,id,inv,entityId,null,p->false);
    }

    public static CitizenInventoryMenu server(MenuType<CitizenInventoryMenu> type,int id,Inventory inv,
                                               CitizenEntity body,Predicate<ServerPlayer> permission) {
        return new CitizenInventoryMenu(type,id,inv,body.getId(),body,permission);
    }

    private CitizenInventoryMenu(MenuType<CitizenInventoryMenu> type,int id,Inventory inv,int entityId,
                                  CitizenEntity body,Predicate<ServerPlayer> permission) {
        super(type,id);
        this.entityId=entityId;
        citizen=body;
        citizenId=body==null?null:body.citizenId();
        bindingEpoch=body==null?0:body.bindingEpoch();
        viewer=inv.player;
        authorization=permission;
        var bag=body==null?new SimpleContainer(BAG):body.inventory();
        for (int i=0;i<BAG;i++) addSlot(new Slot(bag,i,BAG_X+18*(i%9),19+18*(i/9)+(i>=27?4:0)));
        Container gear=body==null?new SimpleContainer(GEAR.length):new Rack(body);
        for (int i=0;i<GEAR.length;i++) {
            var icon=ICONS[i];
            var target=GEAR[i];
            boolean hand=target==EquipmentSlot.OFFHAND;
            addSlot(new Slot(gear,i,hand?98:8,hand?73:19+18*i) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return hand || (citizen==null?viewer:citizen).getEquipmentSlotForItem(stack)==target;
                }
                @Override public int getMaxStackSize() {return hand?super.getMaxStackSize():1;}
                @Override public Pair<ResourceLocation,ResourceLocation> getNoItemIcon() {
                    return Pair.of(InventoryMenu.BLOCK_ATLAS,icon);
                }
            });
        }
        for (int i=0;i<27;i++) addSlot(new Slot(inv,9+i,BAG_X+18*(i%9),114+18*(i/9)));
        for (int i=0;i<9;i++) addSlot(new Slot(inv,i,BAG_X+18*i,172));
    }

    public int entityId() {return entityId;}

    @Override public boolean stillValid(Player player) {
        if (player!=viewer) return false;
        if (citizen==null) return player.level().isClientSide;
        return player instanceof ServerPlayer server && citizen.canOpenInventory(server)
                && citizenId.equals(citizen.citizenId()) && bindingEpoch==citizen.bindingEpoch()
                && authorization.test(server);
    }

    @Override public void clicked(int id,int button,ClickType type,Player player) {
        if (stillValid(player)) super.clicked(id,button,type,player);
    }

    @Override public ItemStack quickMoveStack(Player player,int id) {
        if (!stillValid(player) || id<0 || id>=slots.size()) return ItemStack.EMPTY;
        var source=slots.get(id);
        if (!source.hasItem() || !source.mayPickup(player)) return ItemStack.EMPTY;
        var stack=source.getItem();
        var original=stack.copy();
        if (id<PLAYER) {
            if (!moveItemStackTo(stack,PLAYER,slots.size(),true)) return ItemStack.EMPTY;
        } else {
            int target=-1;
            for (int i=BAG;i<HAND;i++) if (!slots.get(i).hasItem() && slots.get(i).mayPlace(stack)) {
                target=i;
                break;
            }
            if (target<0 && (stack.is(Items.SHIELD) || stack.is(Items.TOTEM_OF_UNDYING)) && !slots.get(HAND).hasItem())
                target=HAND;
            if (target>=0) {
                if (!moveItemStackTo(stack,target,target+1,false)) return ItemStack.EMPTY;
            } else if (!moveItemStackTo(stack,0,BAG,false)) return ItemStack.EMPTY;
        }
        if (stack.getCount()==original.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) source.setByPlayer(ItemStack.EMPTY,original);
        else source.setChanged();
        source.onTake(player,stack);
        return original;
    }

    private static final class Rack extends SimpleContainer {
        private final CitizenEntity body;
        Rack(CitizenEntity body) {super(GEAR.length);this.body=body;}
        @Override public ItemStack getItem(int i) {return body.getItemBySlot(GEAR[i]);}
        @Override public boolean isEmpty() {
            for (var slot:GEAR) if (!body.getItemBySlot(slot).isEmpty()) return false;
            return true;
        }
        @Override public boolean canPlaceItem(int i,ItemStack stack) {
            return GEAR[i]==EquipmentSlot.OFFHAND || body.getEquipmentSlotForItem(stack)==GEAR[i];
        }
        @Override public void setItem(int i,ItemStack stack) {
            if (!stack.isEmpty() && (!canPlaceItem(i,stack) || stack.getCount()>(GEAR[i]==EquipmentSlot.OFFHAND?stack.getMaxStackSize():1)))
                throw new IllegalArgumentException("Invalid equipment");
            body.setItemSlot(GEAR[i],stack);
            body.setDropChance(GEAR[i],2f);
            setChanged();
        }
        @Override public ItemStack removeItem(int i,int amount) {
            if (amount<=0) return ItemStack.EMPTY;
            var current=getItem(i);
            if (amount>=current.getCount()) return removeItemNoUpdate(i);
            var part=current.split(amount);
            setChanged();
            return part;
        }
        @Override public ItemStack removeItemNoUpdate(int i) {
            var worn=getItem(i);
            if (!worn.isEmpty()) setItem(i,ItemStack.EMPTY);
            return worn;
        }
    }
}
