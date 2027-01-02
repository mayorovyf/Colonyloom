package colonyloom.neoforge;

import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.entity.CitizenInventoryMenu;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class CitizenRegistration {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ColonyloomMod.MOD_ID);
    static final DeferredHolder<EntityType<?>, EntityType<CitizenEntity>> CITIZEN = TYPES.register("citizen",
            () -> EntityType.Builder.of(CitizenEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(8).build("colonyloom:citizen"));

    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,ColonyloomMod.MOD_ID);
    static final DeferredHolder<MenuType<?>,MenuType<CitizenInventoryMenu>> INVENTORY=MENUS.register("resident_inventory",
            ()->IMenuTypeExtension.create(CitizenRegistration::clientMenu));

    private static CitizenInventoryMenu clientMenu(int id,net.minecraft.world.entity.player.Inventory inv,
                                                    net.minecraft.network.RegistryFriendlyByteBuf data) {
        return CitizenInventoryMenu.client(INVENTORY.get(),id,inv,data.readVarInt());
    }

    private static net.minecraft.network.chat.Component title(CitizenEntity entity) {
        var life=colonyloom.neoforge.life.LifeMod.service(entity.getServer());
        var state=life==null?null:life.life().byBody(entity.citizenId());
        return state==null?entity.getDisplayName():net.minecraft.network.chat.Component.literal(state.fullName());
    }

    static void register(IEventBus bus) {
        MENUS.register(bus);
        CitizenInventoryMenu.registerOpener((viewer,body,permission)->viewer.openMenu(new SimpleMenuProvider(
                (id,inv,player)->CitizenInventoryMenu.server(INVENTORY.get(),id,inv,body,permission),
                title(body)),buf->buf.writeVarInt(body.getId())).isPresent());
        TYPES.register(bus);
        bus.addListener(CitizenRegistration::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(CITIZEN.get(), CitizenEntity.attributes().build());
    }
}
