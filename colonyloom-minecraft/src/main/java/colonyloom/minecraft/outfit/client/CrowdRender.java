package colonyloom.minecraft.outfit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import dev.elifian.chaoslib.common.cache.object.BakedGeoModel;
import dev.elifian.chaoslib.common.gpu.render.ChaosGpuGeoRenderer;
import dev.elifian.chaoslib.common.gpu.render.ChaosGpuRenderRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

final class CrowdRender {
    private static boolean failed;
    private static final boolean enabled = !Boolean.getBoolean("colonyloom.immediate");
    private static long accepted, declined;

    static boolean eligible(double distanceSquared, boolean special, boolean worldBuffers) {
        return worldBuffers && !special && distanceSquared >= 16 * 16;
    }

    static boolean active(LivingEntity entity, MultiBufferSource buffers) {
        if (!enabled || failed || entity.isInvisible() || entity.hurtTime > 0 || entity.deathTime > 0) return false;
        Minecraft mc = Minecraft.getInstance();
        return eligible(mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.position()),
                mc.shouldEntityAppearGlowing(entity), buffers == mc.renderBuffers().bufferSource());
    }

    static boolean submit(PoseStack stack, BakedGeoModel mesh, ResourceLocation texture, int light, int overlay, int color) {
        if (texture == null || failed || overlay != OverlayTexture.NO_OVERLAY || color != -1) return false;
        try {
            if (!ChaosGpuRenderRuntime.isGpuPathSupported(mesh)
                    || !ChaosGpuRenderRuntime.isInstancedWorldDrawSupported()) return false;
            // Each rigid part already has its animation in the stack. Use the rest-pose overload.
            boolean queued = ChaosGpuGeoRenderer.render(stack, null, null, RenderType.entityCutoutNoCull(texture),
                    texture, null, mesh, light, null, null, null, 1F, mesh);
            if (queued) {
                if (++accepted == 1) LogUtils.getLogger().info("Colonyloom: ChaosLib accepted first GPU part");
            } else declined++;
            return queued;
        } catch (RuntimeException | LinkageError error) {
            failed = true;
            LogUtils.getLogger().warn("Colonyloom: using immediate rendering until reload", error);
            return false;
        }
    }

    static void reset() {
        if (accepted + declined > 0) LogUtils.getLogger().info("Colonyloom: ChaosLib accepted {} parts, declined {}", accepted, declined);
        accepted = declined = 0;
        failed = false;
    }
}
