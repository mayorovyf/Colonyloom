package colonyloom.minecraft.outfit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.elifian.chaoslib.common.api.block.ChaosEntityModelGeometry;
import dev.elifian.chaoslib.common.cache.object.BakedGeoModel;
import dev.elifian.chaoslib.common.util.GeoImmediateRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.LivingEntity;

/** Rebuilt on resource reload. Animation remains owned by HumanoidModel. */
public final class ResidentModel<T extends LivingEntity> extends HumanoidModel<T> {
    net.minecraft.resources.ResourceLocation crowdTexture;
    private final ModelPart[] parts;
    private final BakedGeoModel[] geometry;

    public ResidentModel(ModelPart root) {
        super(root);
        parts = new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg, hat};
        geometry = new BakedGeoModel[parts.length];
        for (int i = 0; i < parts.length; i++) {
            ModelPart part = parts[i];
            PartPose pose = part.storePose();
            try {
                part.loadPose(PartPose.ZERO);
                geometry[i] = ChaosEntityModelGeometry.bake(part, new PoseStack());
            } finally {
                part.loadPose(pose);
            }
        }
    }

    @Override
    public void setupAnim(T actor,float stride,float amount,float time,float yaw,float pitch) {
        boolean right=actor.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
        var main=actor.getMainHandItem().isEmpty()?ArmPose.EMPTY:ArmPose.ITEM;
        var off=actor.getOffhandItem().isEmpty()?ArmPose.EMPTY:ArmPose.ITEM;
        if (actor.isBlocking()) {
            if (actor.getUsedItemHand()==net.minecraft.world.InteractionHand.OFF_HAND) off=ArmPose.BLOCK;
            else main=ArmPose.BLOCK;
        }
        rightArmPose=right?main:off;
        leftArmPose=right?off:main;
        body.yRot=0;
        super.setupAnim(actor,stride,amount,time,yaw,pitch);
        body.zRot=0;
        if (actor.isSleeping()) {
            body.xRot=body.yRot=0;
            head.xRot=0; head.yRot=0; head.zRot=.12f;
            rightArm.xRot=leftArm.xRot=-.08f;
            rightArm.zRot=.1f;leftArm.zRot=-.1f;
            rightLeg.xRot=leftLeg.xRot=0;
            hat.copyFrom(head);
            return;
        }
        if (actor.isSwimming() || actor.isFallFlying() || riding || crouching) return;
        float phase=time*.077f+actor.getId()*.93f;
        float breath=(float)Math.sin(phase)*.025f*(1-Math.min(amount,1));
        head.xRot+=breath*.6f;
        hat.copyFrom(head);
        if (attackTime>0 && attackTime<1) {
            float force=(float)Math.sin(Math.PI*attackTime);
            var active=actor.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT?rightArm:leftArm;
            var other=active==rightArm?leftArm:rightArm;
            body.xRot+=force*.14f;
            active.xRot-=force*.22f;
            other.xRot-=force*.28f;
        } else {
            float walk=Math.min(1,amount);
            float roll=(float)Math.cos(stride*.6662f)*walk;
            if (rightArmPose==ArmPose.EMPTY) rightArm.xRot=rightArm.xRot*.81f+breath;
            if (leftArmPose==ArmPose.EMPTY) leftArm.xRot=leftArm.xRot*.81f+breath;
            body.xRot=.065f*walk;
            body.yRot=.075f*roll;
            body.zRot=.024f*roll;
            rightArm.z=5f*(float)Math.sin(body.yRot);
            leftArm.z=-rightArm.z;
        }
    }

    // Match AgeableListModel's two passes. Entity attribute scaling is applied upstream.
    static void scaleYoung(PoseStack stack, boolean head) {
        float scale = head ? 0.75F : 0.5F;
        stack.scale(scale, scale, scale);
        stack.translate(0F, head ? 1F : 1.5F, 0F);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay, int color) {
        for (int i = 0; i < parts.length; i++) {
            ModelPart part = parts[i];
            if (!part.visible || part.skipDraw) continue;
            stack.pushPose();
            try {
                if (young) scaleYoung(stack, part == head);
                part.translateAndRotate(stack);
                if (CrowdRender.submit(stack, geometry[i], crowdTexture, light, overlay, color)) continue;
                // Minecraft uses ARGB, ChaosLib 26.1.1 uses RGBA.
                GeoImmediateRenderer.renderModel(geometry[i], stack, buffer, light, overlay, Integer.rotateLeft(color, 8));
            } finally {
                stack.popPose();
            }
        }
    }
}
