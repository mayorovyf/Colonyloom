package colonyloom.neoforge;

import colonyloom.minecraft.client.ColonyloomClientBootstrap;
import colonyloom.minecraft.client.entity.CitizenRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@Mod(value = ColonyloomMod.MOD_ID, dist = Dist.CLIENT)
public final class ColonyloomClientMod {
    private final ColonyloomClientBootstrap bootstrap = new ColonyloomClientBootstrap();
    private final colonyloom.minecraft.client.management.ManagementClient management;

    public ColonyloomClientMod(IEventBus modEventBus,net.neoforged.fml.ModContainer container) {
        management=new colonyloom.minecraft.client.management.ManagementClient(
                payload -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(payload),container.getModInfo().getVersion().toString());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn event) -> management.connected());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) -> management.disconnected());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((ManagementClientPayloadEvent event) -> management.handle(event.payload()));
        modEventBus.addListener(this::onClientSetup);
        modEventBus.addListener(this::registerRenderers);
        modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event)->
                event.register(CitizenRegistration.INVENTORY.get(),colonyloom.minecraft.client.entity.CitizenInventoryScreen::new));
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        // FML dispatches setup in parallel; client access belongs in queued main-thread work.
        event.enqueueWork(bootstrap::initialize);
    }

    private void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CitizenRegistration.CITIZEN.get(), CitizenRenderer::new);
    }
}
