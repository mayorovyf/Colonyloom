package colonyloom.minecraft.client.entity;

import colonyloom.minecraft.entity.CitizenEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Physical-client only; reuses vanilla humanoid geometry and texture without server state. */
public final class CitizenRenderer extends HumanoidMobRenderer<CitizenEntity, HumanoidModel<CitizenEntity>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/zombie/zombie.png");

    public CitizenRenderer(EntityRendererProvider.Context context) {
        super(context, new colonyloom.minecraft.outfit.client.ResidentModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.5F);
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),context.getModelManager()));
    }

    @Override protected boolean shouldShowName(CitizenEntity citizen) {
        return !(net.minecraft.client.Minecraft.getInstance().screen instanceof CitizenInventoryScreen)
                && super.shouldShowName(citizen);
    }

    @Override
    public ResourceLocation getTextureLocation(CitizenEntity entity) {
        return TEXTURE;
    }
}
