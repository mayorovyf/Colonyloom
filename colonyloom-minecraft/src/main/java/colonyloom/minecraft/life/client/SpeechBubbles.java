package colonyloom.minecraft.life.client;

import colonyloom.minecraft.life.LifeText;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

public final class SpeechBubbles {
    static final int teen_pro_YT_WIDTH = 160;
    static final double teen_pro_YT_RANGE = 24.0D;

    private SpeechBubbles() {}

    public static void render(LivingEntity entity, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        if (Minecraft.getInstance().screen instanceof colonyloom.minecraft.client.entity.CitizenInventoryScreen) return;
        String spec = ResidentVisuals.speech(entity.getId());
        if (spec == null || entity.isInvisible()) return;
        Minecraft minecraft = Minecraft.getInstance();
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        if (dispatcher.distanceToSqr(entity) > teen_pro_YT_RANGE * teen_pro_YT_RANGE) return;
        Font font = minecraft.font;
        String plain=ChatFormatting.stripFormatting(LifeText.any(spec).getString());
        if (plain==null || plain.isBlank()) return;
        List<FormattedCharSequence> lines=font.split(Component.literal(plain),teen_pro_YT_WIDTH);
        if (lines.isEmpty()) return;
        if (lines.size()>3) lines=lines.subList(0,3);
        int width=0;
        for (var line:lines) width=Math.max(width,font.width(line));
        poseStack.pushPose();
        try {
            poseStack.translate(0.0D,entity.getBbHeight()+(entity.hasCustomName()?0.88D:0.62D)+0.275D*(lines.size()-1),0.0D);
            poseStack.mulPose(dispatcher.cameraOrientation());
            poseStack.scale(0.025F,-0.025F,0.025F);
            Matrix4f matrix=poseStack.last().pose();
            // The font's built-in background can overlap the glyphs when batched. Keep the plate behind the text.
            float half=(width+1)/2+4, bottom=lines.size()*11;
            var plate=buffer.getBuffer(RenderType.textBackground());
            int bg=0xff121a19;
            plate.addVertex(matrix,-half,-3,-1.25f).setColor(bg).setLight(LightTexture.FULL_BRIGHT);
            plate.addVertex(matrix,-half,bottom,-1.25f).setColor(bg).setLight(LightTexture.FULL_BRIGHT);
            plate.addVertex(matrix,half,bottom,-1.25f).setColor(bg).setLight(LightTexture.FULL_BRIGHT);
            plate.addVertex(matrix,half,-3,-1.25f).setColor(bg).setLight(LightTexture.FULL_BRIGHT);
            for (int i=0;i<lines.size();i++) {
                var line=lines.get(i);
                font.drawInBatch(line,-font.width(line)/2f,i*11f,0xffffffff,false,matrix,buffer,
                        Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
            }
        } finally { poseStack.popPose(); }
    }
}
