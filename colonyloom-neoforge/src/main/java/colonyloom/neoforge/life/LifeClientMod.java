package colonyloom.neoforge.life;

import colonyloom.minecraft.client.entity.CitizenRenderer;
import colonyloom.minecraft.entity.CitizenEntity;
import colonyloom.minecraft.life.client.ChildRenderer;
import colonyloom.minecraft.life.client.LifeClient;
import colonyloom.minecraft.life.client.ResidentVisuals;
import colonyloom.minecraft.life.client.SpeechBubbles;
import colonyloom.minecraft.life.entity.ResidentChildEntity;
import colonyloom.minecraft.outfit.client.OutfitLayer;
import colonyloom.minecraft.outfit.client.OutfitModels;
import colonyloom.minecraft.outfit.client.OutfitVisibility;
import com.mojang.logging.LogUtils;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

@Mod(value = LifeMod.teen_pro_YT_MOD_ID, dist = Dist.CLIENT)
public final class LifeClientMod {
    private static final Logger teen_pro_YT_LOGGER = LogUtils.getLogger();
    private static boolean teen_pro_YT_renderFailed, teen_pro_YT_speechFailed, teen_pro_YT_tickFailed;

    private static colonyloom.minecraft.life.net.LifePayloads.Bearing bearing;
    private static long received;

    public LifeClientMod(IEventBus modBus) {
        LifeNetwork.client(payload -> {
            if (payload instanceof colonyloom.minecraft.life.net.LifePayloads.Bearing b) {
                bearing=b;
                received=net.minecraft.Util.getMillis();
            } else LifeClient.handle(payload);
        });
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(() ->
                net.minecraft.client.renderer.item.ItemProperties.register(LifeMod.COMPASS.get(),
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("colonyloom","bearing"),
                    (stack,level,entity,seed) -> {
                        var player=net.minecraft.client.Minecraft.getInstance().player;
                        if (player==null || !player.isCreative() || !player.isHolding(LifeMod.COMPASS.get())
                                || bearing==null || !bearing.valid() || net.minecraft.Util.getMillis()-received>2200) return 0F;
                        return colonyloom.minecraft.life.VillageLocator.frame(bearing.x()+0.5-player.getX(),
                                bearing.z()+0.5-player.getZ(),player.getYRot())/32F;
                    })));
        LifeClient.sender(payload -> PacketDistributor.sendToServer(payload));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)
                        manager -> { OutfitModels.clear(); teen_pro_YT_renderFailed = false; }));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderLevelStageEvent event) -> {
            if (event.getStage()==net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_PARTICLES)
                colonyloom.minecraft.life.client.SiteGhost.draw(event.getPoseStack(),event.getCamera());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.InputEvent.Key event) -> {
            if (event.getKey()==72 && event.getAction()==1) colonyloom.minecraft.life.client.SiteGhost.back();
        });
        modBus.addListener(LifeClientMod::renderers);
        modBus.addListener(LifeClientMod::layers);
        NeoForge.EVENT_BUS.addListener(LifeClientMod::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LifeClientMod::beforeRender);
        NeoForge.EVENT_BUS.addListener(LifeClientMod::afterRender);
        NeoForge.EVENT_BUS.addListener(LifeClientMod::left);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> { bearing=null; colonyloom.minecraft.life.client.SiteGhost.clear(); LifeClient.clear(); OutfitModels.clear(); });
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(LifeMod.teen_pro_YT_CHILD.get(), ChildRenderer::new);
    }

    private static void layers(EntityRenderersEvent.AddLayers event) {
        for (EntityType<?> type : event.getEntityTypes()) {
            EntityRenderer<?> renderer = event.getRenderer(type);
            if (renderer instanceof CitizenRenderer citizen) citizen.addLayer(new OutfitLayer<>(citizen));
        }
    }

    private static void tick(ClientTickEvent.Post event) {
        try {
            ResidentVisuals.tick();
        } catch (RuntimeException failure) {
            if (!teen_pro_YT_tickFailed) teen_pro_YT_LOGGER.error("Colonyloom life client tick failed; later failures are not logged", failure);
            teen_pro_YT_tickFailed = true;
        }
    }

    static boolean dressed(Entity entity) {
        return entity instanceof CitizenEntity || entity instanceof ResidentChildEntity;
    }

    private static void beforeRender(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (teen_pro_YT_renderFailed || !dressed(entity) || !(event.getRenderer().getModel() instanceof HumanoidModel<?> model)) return;
        try {
            OutfitVisibility.before(model, entity, event.getMultiBufferSource());
        } catch (RuntimeException failure) {
            teen_pro_YT_renderFailed = true;
            OutfitModels.disable();
            OutfitVisibility.after(model);
            teen_pro_YT_LOGGER.error("Colonyloom outfits are switched off after a render failure", failure);
        }
    }

    private static void afterRender(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (!dressed(entity)) return;
        if (event.getRenderer().getModel() instanceof HumanoidModel<?> model) OutfitVisibility.after(model);
        if (teen_pro_YT_speechFailed) return;
        try {
            SpeechBubbles.render(entity, event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
        } catch (RuntimeException failure) {
            teen_pro_YT_speechFailed = true;
            teen_pro_YT_LOGGER.error("Colonyloom speech bubbles are switched off after a render failure", failure);
        }
    }

    private static void left(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) ResidentVisuals.forget(event.getEntity().getId());
    }
}
